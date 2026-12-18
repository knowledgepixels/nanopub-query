# Design: revoke & re-assign space roles (authorization-scoped latest-wins)

Status: **implemented** (issue [#129]; branch `feat/issue-129-role-revocation`), server side only.
Scope: this document covers the **nanopub-query** work. The **Nanodash** side needs publishing templates for the
two new vocabulary terms (see §8) — tracked separately.

## 1. Context & goal

Before this change a granted space role could be revoked **only by the original granter** — the same signing key,
via `npx:invalidates` gated by `samePublisherClause` (issue #112, `AuthorityResolver.samePublisherClause`). So an
admin could not revoke a member another admin admitted, and a member could not leave on their own.

The goal is to support **revocation** and **re-assignment** of roles at the *key* level, reusing the
authorization-scoped latest-wins model already proven for preset assignments (issue #302, see
`design-preset-role-materialization.md`). `npx:invalidates` stays for *nanopub-level* undo ("this exact statement was
a mistake"); the new negatives are *key-level* ("the agent no longer holds this role, however it was granted").

**Model.** The state of an `(agent, role, spaceRef)` key (instantiation) or `(role, spaceRef)` key (attachment) is
the sign of the **latest authorized assertion** by `dct:created`, with a subject-IRI tiebreak, **active-by-default**.
This mirrors `gen:DeactivatedPresetAssignment` (`GEN.java`): a revocation is just a newer authorized row that happens
to be negative; re-assignment is a newer positive row; toggling falls out for free.

## 2. Vocabulary (two new, previously-unused terms)

### Instantiation revocation — `gen:RevokedRoleInstantiation`

A typed node, in its own nanopub, keyed on `(space, agent, role)`:

```turtle
:r a gen:RevokedRoleInstantiation ;
   gen:forSpace <space> ;
   gen:forAgent <agent> ;     # whose role is revoked
   gen:hasRole  <roleIRI> .   # the role revoked (version-pinned, matches the materialized key)
# pubinfo carries dct:created (the latest-wins key) + the signature (= the revoker)
```

One form covers every tier. A predicate / back-compat role only materializes via a declared `gen:hasRole`
attachment, so every non-admin role has a role IRI to key on. **Admin is keyed on `gen:hasRole gen:AdminRole`**
(decision D1, §6) — the admin tier carries no per-role IRI, so the admin role *type* serves as the role key,
matching the `npa:hasRoleType gen:AdminRole` the admin tier stamps.

(`GEN.java` also gains the input predicates `gen:forSpace` / `gen:forAgent` used by this node shape.)

### Attachment revocation — `gen:detachedRole`

A single predicate triple, keyed on `(space, role)` — the stative antonym of `gen:hasRole`:

```turtle
<space> gen:detachedRole <roleIRI> .   # role no longer available in the space; admin-authored
```

Auto-typed like `gen:hasRole` (single-predicate-assertion). A winning detachment removes the role's availability, so
direct **and** preset-derived attachments — and the instantiations anchored on them — drop out (the cascade).

### State-side extraction terms (`SpacesVocab.java`)

`npa:RoleRevocation` / `npa:RoleDetachment` (RDF types on extraction rows), `npa:revokedRole` (the role IRI carried),
and minters `forRoleRevocation(artifactCode, agent⊕role hash)` / `forRoleDetachment(artifactCode, role hash)` in new
`nparev:` / `npadet:` namespaces (so negatives never collide with the `npari:` / `npara:` positives of the same
nanopub).

## 3. Authorization matrix — who may publish a *winning* assertion

| Target role | May set the latest (winning) assertion |
|---|---|
| **root admin** | **nobody at runtime** — constitutional (§5) |
| admin | **root admins**, **+ self** (decision D7, §6) |
| maintainer | admins |
| member | admins, maintainers |
| observer | admins, maintainers, members, **+ self** |

- **Self may always *revoke* its own role (leave) at any tier** (`signer == forAgent`), *except* root admins
  (decision D2, §6). Self may only *assign* at observer (self-attest) — unchanged.
- Equivalently for the non-admin tiers: **a revoker must hold a tier strictly higher than the target**
  (admin > maintainer > member > observer), or be the assignee. The admin tier follows the same shape with the root
  admins as the tier above: **an admin is revoked only by a root admin of the ref, or leaves by itself**. A non-root
  admin cannot revoke another admin (decision D7, §6).
- Forgeability is handled exactly as in #302: the candidate set is filtered to authorized publishers *before*
  `MAX(dct:created)`, so a postdated nanopub from an unauthorized key cannot win. Among co-equal admins it is
  "latest *claimed* time wins" — a shared-clock-trust assumption, fine within a mutually-trusting admin set. For
  admin targets the co-equal set is the root admins only.
- Authorization is evaluated against the **current** materialized tier sets each cycle (self-healing), matching the
  preset precedent — it is not frozen at authoring time (decision D-default).

## 4. Implementation (`AuthorityResolver.java`)

Negatives never materialize as final-state rows. Each is consumed where its key is bound, via a pair:
**(a)** an inline suppression `FILTER NOT EXISTS` in the relevant INSERT tier (prevents (re-)materialization), and
**(b)** a displacement `DELETE` run by `applyInvalidations` in every cycle whose delta holds a negative of that kind
(removes already-materialized rows when the negative arrives in a later cycle; cycles without one skip it, see
`AuthorityResolver.DeltaKinds`). Both are required because the cycle is incremental and the periodic full rebuild
only runs when `npa:needsFullRebuild` is set.

The latest-wins comparison is `COALESCE(?negCreated, epoch) > COALESCE(?candCreated, epoch)` with a
`STR()` subject tiebreak (decision D3, §6 — missing `dct:created` sorts as epoch).

| Tier / template | Inline filter | Displacement DELETE | Structural? |
|---|---|---|---|
| `nonAdminTierUpdate` (maintainer/member/observer) | `nonAdminRevocationSuppressionFilter(tierClass)` | `roleRevocationDelete` | **Yes** — a revoked maintainer/member is a sub-granting authority (§8) |
| `adminTierUpdate` | `adminRevocationSuppressionFilter` (+ root exemption) | `adminRevocationDelete` (+ root exemption) | **Yes** — admin RIs feed downstream |
| `attachmentValidationUpdate` (direct) | `roleDetachmentSuppressionFilter("attCreated","ra")` | `roleDetachmentDelete` | **Yes** — cascade |
| `presetAttachmentValidationUpdate` (preset-derived) | `roleDetachmentSuppressionFilter("created","pa")` | (same `roleDetachmentDelete`) | **Yes** — cascade |

**Admin authority arms.** Admin-target revocations use their own single builder, `adminRevocationAuthorityArms()`:
a UNION of a *root-admin* arm (`revokerRootAdminGraphBlock`: the revoking key resolves via the mirrored
`AccountState` to an agent the ref's root definition names with `npa:hasRootAdmin`), the same for the signer of the
root definition (`revokerImpliedRootAdminGraphBlock`, §5a), and the self arm. It is consumed
by both `adminRevocationSuppressionFilter` and `adminRevocationCheckWhere`. The root-admin arm reads the seed in
`npa:spacesGraph`, **not** the materialized admin rows, so it holds from the first admin-tier pass of a full build.

**Non-admin authority arms.** The matrix is encoded **once** in `revocationAuthorityArmsGeneric()` — a UNION of admin / tiered /
self arms keyed on a bound `?tier` (the target role's tier), each higher-tier arm guarded by a `FILTER` on `?tier`.
Both paths consume it: the displacement DELETE binds `?tier` from the row's `npa:hasRoleType`; the inline suppression
filter binds `?tier` to its compile-time `tierClass` (`BIND(<tierClass> AS ?tier)`). One source of truth ⇒ suppression
and re-materialization can never authorize different revokers and flip-flop a row. **Authority derives from the target
tier, never from the positive arm's `publisherConstraint`** — otherwise the split `member(admin-pub)` /
`member(maint-pub)` INSERT arms would each test against only their own publisher class, leaving a hole (the
"multi-arm hazard").

**Aliases.** The negative's named space is matched against any IRI denoting the ref — its canonical
`npa:spaceIri` or a validated `npa:sameAsSpace` alias (issue #113) — so an alias-named revocation/detachment is not a
silent no-op. **Exception: an admin-target revocation must name the ref's own `npa:spaceIri`** (decision D8, §6); an
alias-named one is inert. Revocation does not propagate to sub-spaces (per-ref keying isolates this).

**Detachment cascade.** A winning `gen:detachedRole` deletes the `(ref, role)` `gen:RoleAssignment` rows (direct +
preset-derived) and sets `needsFullRebuild`; the instantiations anchored on the removed attachment are dropped on the
next periodic rebuild, where the attachment-tier inline filters keep the role suppressed. Non-sticky (decision
D5): a newer attachment / preset assignment (newer `dct:created`) out-ranks the detachment and re-attaches.

## 5. Root admins are un-revokable (strict)

Root admins (`npa:hasRootAdmin` in the root `gen:Space` nanopub) are **constitutional**: sourced only from the
root-def seed (#110), never assignable or revocable at runtime. Implemented by **deriving on demand**, not a stamp —
both the admin inline filter and `adminRevocationCheckWhere` carry a nested guard:

```sparql
FILTER NOT EXISTS {
  GRAPH <spacesGraph> {
    ?spaceRef npa:rootNanopub ?rootNp .
    ?def a npa:SpaceDefinition ; npa:forSpaceRef ?spaceRef ; npa:viaNanopub ?rootNp ; npa:hasRootAdmin ?agent .
  }
}
```

so any revocation against a root admin is structurally inert. This **overrides self-leave** (decision D2): a root
admin who wants out must migrate the ref. No re-stamp, no re-ingest, zero consumer impact.

## 5a. The signer of the root definition is a root admin

The key that signs a root definition can always retract it (retraction is honoured from the same key), and
retracting the last live definition removes the ref with every role in it. That power sits above every admin, so
the agent who holds it is a root admin of the ref, whether the definition names them or not. Without this, an agent
with no role in a space could end it, which is the one way a lower tier could change who holds a higher one.

- **Rule.** Root admins of a ref = the agents its root definition names with `gen:hasAdmin` (`npa:hasRootAdmin`)
  **plus** the agent for whom the trust state approves the key that signed the root definition.
- **A root definition counts only under an approved key.** A root definition signed with a key that is approved
  for nobody implies nobody and seeds nobody: the admins it names are no root admins, so the ref has no admin and
  with that no role, attachment, alias or maintained resource. Otherwise the holder of that key, who has no role,
  could still retract the definition and end the space. With the rule, every root definition that counts can only
  be retracted by a root admin. The ref gets its admins with the state graph that is built after the key is
  approved (the trust state is fixed for the lifetime of a state graph).
- **A later definition keeps a ref alive only if a root admin signs it.** A ref is alive while its root definition,
  or a later definition signed with the key of the root definition or by a root admin of the ref, is not
  invalidated. Anybody can publish a later definition for any ref, so one by another agent counts for nothing:
  it neither brings a ref back after its root admins retracted every definition, nor can its own retraction end
  the ref. Admins by grant do not count here, only root admins, which follow from the root definition and the
  trust state alone, so the check does not depend on the admin closure that it gates.
- **Best practice.** A root definition should still name its signer among its admins. The admin set can then be
  read from the assertion alone, and consumers that do not know this rule see the same admins. For such a
  definition nothing changes: no marker is written and the state graph is the same as before.
- **Consequence.** Whoever sets up a space on behalf of others becomes a permanent root admin of it (§5, D2). To
  avoid that, the root definition has to be published by one of the intended admins.

Implementation (no change to the extraction graph, so no re-extraction):

- `impliedRootAdminMarkUpdate` writes `?spaceRef npa:hasImpliedRootAdmin ?agent` into the state graph for the
  signer of the root definition (the `npa:SpaceDefinition` whose `npa:viaNanopub` is the ref's `npa:rootNanopub`),
  resolved through the mirrored `npa:AccountState` rows, where the definition does not name that agent. The marker
  depends only on the root definition and the trust state, so it is written when the root definition arrives and
  never removed.
- `impliedRootAdminRowUpdate` gives such an agent an admin row for a live ref (`npa:viaNanopub` = the root
  nanopub), unless they already have one. Both run before the admin tier, whose closed-over branch then reads the
  row like any other. The row step has no load-number filter, so the row is put back in the cycle in which
  `adminInvalidationDelete` removed it because the root nanopub was superseded by a continuation revision.
- `impliedRootAdminDeadRefDelete` removes the row when the ref dies through the retraction of a later definition
  (structural, like every admin-row removal).
- The exemption of §5 and the root-admin arm of §4 read the marker next to `npa:hasRootAdmin`, so the signer
  cannot be revoked and can revoke admins.

- The seed branch of `adminTierUpdate` requires an `npa:AccountState` row for the key of the root definition
  (`npa:pubkeyHash` on the `npa:SpaceDefinition` that carries `npa:hasRootAdmin`).

An existing state graph gets the markers of earlier root definitions with its next full build, and loses the
admins of a ref whose root definition has a key without approval with that build as well.

## 6. Decisions

| # | Decision | Resolution |
|---|---|---|
| D1 | Admin-revocation shape (admin tier has no `gen:hasRole`) | Carry **`gen:hasRole gen:AdminRole`**; one vocab term, one extraction path; matches the stamped `npa:hasRoleType gen:AdminRole`. Needs a Nanodash template convention (§9). |
| D2 | Can a root admin self-leave? | **No.** The `hasRootAdmin` exemption overrides self-leave; root admins are permanent for the ref's lifetime. |
| D3 | Missing `dct:created` (not currently mandatory; `addProvenance` emits it only when present) | **Treat missing as epoch** (sorts oldest). `COALESCE(?c, epoch)` on both sides; a positive without a timestamp always loses, a negative without one is inert. |
| D6 | Un-revoke via `npx:invalidates`? | **No.** The negative is *not* wrapped in `invalidationFilter`; the only un-revoke path is a newer authorized re-assignment. |
| D7 | Who may revoke a (non-root) admin? | **Root admins of the ref, or the admin itself.** Not peer admins (the original #129 rule). With peer revocation, whether a revocation counts depends on the admin set it changes: two admins revoking each other have two consistent outcomes, and an admin revoking its own granter has none, so the materialized result was fixed only by evaluation order. Root-admin and self authority are both decided by data the admin closure does not produce (root definition, trust state), which keeps the admin tier a monotone fixed point with a unique result. It also fixes a full-build gap: the peer arm required the revoker's *materialized* admin row, which does not exist yet in the pass that admits the revoker's own grantees, so a from-scratch build admitted a revoked admin. |
| D8 | May an admin revocation name the space by an alias? | **No — only by the ref's own Space IRI.** The alias edges are admitted *after* the admin tier and depend on its result (authority gate + anti-hijack read the admin set). An alias-named admin revocation was therefore missed by a from-scratch build (alias not yet known when the admin tier runs) but applied by the incremental displacement DELETE (alias already in the state), so the same records gave two different admin sets, and a full rebuild brought a revoked admin back. Non-admin revocations and detachments keep accepting aliases: their tiers run after the alias pass. |
| D5 | `detachedRole` vs preset re-attach | **Non-sticky** plain latest-wins; a newer `PresetAssignment` re-attaches. Sticky opt-out is a v2 follow-up. |

## 7. Backwards compatibility

Fully back-compat, given the unused negative-assignment vocabulary:
- **No existing nanopub is reinterpreted** — nothing already published matches the new terms, so all current
  memberships stay active.
- **Active-by-default overlay, not a rewrite** — with zero negatives in existing data the latest assertion on every
  key is always positive → identical to today. `npx:invalidates` keeps working unchanged.
- **No state-graph shape change** — negatives never materialize as rows; root admins use derive-on-demand. Active
  rows look as today, no consumer repoint.
- **No re-ingest** — extractor + resolver changes take effect on the normal periodic rebuild from already-ingested
  data (a redeploy, not a re-sync).
- **Mixed-version fleet fails open** — un-upgraded servers ignore the unknown vocab and keep the member; full effect
  once the fleet is upgraded.

## 8. Known limitations (surfaced by code review — decide before public rollout)

1. **Fail-open resurrection on revoker departure (model-level; shared with #302).** Authorization is evaluated
   against the *current* materialized role set each cycle. For a *negative* assertion this fails **open**: if the
   revoker later loses the tier that authorized the revocation, the suppression lifts and the revoked grant
   re-materializes on the next rebuild. Concretely: admin B grants X a member role, admin A revokes it, A then
   leaves → X's grant (still authorized by B) reappears, undoing A's revocation. This applies to the non-admin
   tiers and to detachments; **admin-target revocations are not affected** since D7, because a root admin cannot
   lose its status and a self-revocation is authorized by the trust state alone. The same property exists in #302 preset deactivation
   (a deactivating admin who leaves reactivates the preset). The threat model treats admin↔admin churn as low-risk
   (mutually-trusting admin set). **Accepted as intended behaviour** (issue author, 2026-06-26): such resurrections
   are fine — no change. Documented here so the property is explicit; revisiting would need sticky-once-applied
   revocations or authorization snapshotting (historical tier membership).
2. **Missing `dct:created` ⇒ a re-grant can be wrong-dropped (decision D3 consequence).** A positive lacking a
   timestamp sorts as epoch and loses to *any* timestamped negative — including an *older* revocation. A legit
   re-grant published without `dct:created` stays invisible until a newer timestamped grant arrives. Mitigation:
   **Nanodash must stamp `dct:created` on every role assign/revoke/attach/detach nanopub** (§9). This is the chosen
   D3 semantics, not a code defect, but it makes the Nanodash stamping requirement load-bearing.
3. **Stale-authorization window for cascades (consistent with existing structural deletes).** A detachment or admin
   revocation removes the directly-keyed row in-cycle but the downstream instantiations anchored on it are only
   dropped on the next periodic full rebuild (`needsFullRebuild`), not immediately. Between the two, those members
   remain queryable. Identical to the existing preset / alias / sub-space convenience-edge policy; bounded by the
   rebuild cadence.
4. **`gen:detachedRole` recognition depends on nanopub typing (same as `gen:hasRole`).** A detachment is dispatched
   via `NanopubUtils.getTypes` — single-predicate-assertion auto-typing or an explicit
   `npx:hasNanopubType gen:detachedRole`. A detachment nanopub with extra assertion triples and no explicit type
   marker would not be recognized. Nanodash templates must publish detachments as single-predicate assertions or with
   the explicit type marker (§9) — the same convention `gen:hasRole` attachments already rely on.

## 9. Nanodash follow-ups (tracked separately)

- **Admin revocations must name the space by its own IRI, not an alias** (D8), and are only effective when signed by
  a root admin or the assignee (D7). Templates / actions offering "revoke admin" should follow both.
- Publishing templates for `gen:RevokedRoleInstantiation` (incl. the **`gen:hasRole gen:AdminRole`** admin
  convention) and `gen:detachedRole`. Both **must stamp `dct:created`** (the latest-wins key).
- Canary the role-reading published query nanopubs (`get-space-members` / role listings, the admins listing, the
  ref-scoped preset listing) before merge — a revoked member/observer/admin (non-root) disappears, a detached role's
  holders disappear, a root admin sticks. See `canary-checklist-spaceref-1.15.md` and
  `verify_published_query_consumers`.

## 10. Tests

- `SpacesExtractorTest` — extraction of both negatives (incl. admin `gen:AdminRole`, missing-field no-op,
  `TRIGGER_TYPES` membership).
- `AuthorityResolverRevocationTest` — SPARQL string-contract assertions (latest-wins on `dct:created`, epoch
  fallback, the per-tier authority matrix, the multi-arm hazard, root exemption, no `npx:invalidates`, detachment
  covering direct + preset-derived).
- `AuthorityResolverRevocationBehaviorTest` — in-memory runtime behaviour: inline suppression, re-assignment-wins,
  unauthorized-revoker ignored, maintainer-revokes-member, observer self-leave, displacement delete, detachment
  displacement; admin revocation by a root admin, peer-admin revocation inert, mutual peer revocation leaves both in
  place, admin self-leave (root admin exempt), and the admin tier run from scratch applying a root admin's
  revocation before any admin row is materialized (D7).
- `AuthorityResolverAliasAdminRevocationTest` — an admin revocation gives the same admin set from scratch and
  incrementally: effective when it names the ref's own IRI, inert when it names an alias (D8).

## References

- Issue [#129]. Precedents: #302 / #121 / #122 (preset latest-wins), #112 (granter-only gate, superseded for the key
  level), #110 (root-admin seed), #113 (alias authority), #125 / #127 (role-type stamp).
- `design-preset-role-materialization.md`, `design-spaceref-isolation.md`, `design-space-repositories.md`,
  `canary-checklist-spaceref-1.15.md`, `sparql-quirks.md`.

[#129]: https://github.com/knowledgepixels/nanopub-query/issues/129
