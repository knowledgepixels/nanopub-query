# Design: Space Repositories in Nanopub Query

## Context

Today Nanodash computes Space membership client-side via a chain of API queries (`GET_ADMINS` → `GET_SPACE_MEMBER_ROLES` → `GET_SPACE_MEMBERS` → `GET_VIEW_DISPLAYS`) against `full`/`meta`. It's slow and puts the membership logic in the wrong place. This design moves that calculation server-side, into a new `spaces` repo.

## Space Identity

Prefixes: `gen:` = `<https://w3id.org/kpxl/gen/terms/>`, `npa:` = `<http://purl.org/nanopub/admin/>`.

A space is identified by a **space ref** of the form `<NPID>_<SPACEIRIHASH>`:
- **NPID** — trusty-URI artifact code of the **root nanopub**.
- **SPACEIRIHASH** — `Utils.createHash(<Space IRI>)`, same pattern as `type_<HASH>`.

Every space-defining nanopub declares its root via `gen:hasRootDefinition` (self-referential for the root itself; pointing at the original root for any update).

For backwards compatibility during the transition phase, a `gen:Space`-typed nanopub *without* a `gen:hasRootDefinition` triple is still accepted: the declaration nanopub is treated as its own root. Each such declaration therefore produces its own space ref (per declaration, not shared across declarations for the same Space IRI). To be phased out once existing deployments have republished with explicit roots.

## Role types

Four `gen:SpaceMemberRole` subclasses, each with a distinct grant rule. The grant rule names which publishers' role-instantiation nanopubs the materializer accepts as evidence for that tier:

| Type | How it's granted (publisher of the RoleInstantiation) |
|------|-------------------------------------------------------|
| `gen:AdminRole`      | Single hardcoded instance `<https://w3id.org/np/RA_eEJjQbxzSqYSwPzfjzOZi5sMPpUmHskFNsgJYSws8I/adminRole>`, defining `gen:hasAdmin`. Granted by an existing admin (transitive admin chain seeded from the trust state's space-root admin list). No other admin roles. |
| `gen:MaintainerRole` | Granted by an admin. |
| `gen:MemberRole`     | Granted by an admin or a maintainer. |
| `gen:ObserverRole`   | Granted by an admin, maintainer, or member; or self-attested by the agent. **Default** when a role definition doesn't declare a tier subclass. |

Downward-only chain: each tier accepts grants from itself and any tier above it (admin > maintainer > member > observer). Self-attestation is unique to observer — it's the only tier where "publisher == agent" is a valid evidence path. This keeps observer accessible enough to be the safe default, while still admitting top-down grants so an admin's "X is the speaker" nanopub validates even when the speaker role didn't explicitly declare its tier.

Per-tier privilege enforcement (what each tier may do *inside* a space) is Nanodash's concern, out of scope here. This table only describes grant-time evidence rules.

## What's In the `spaces` Repo

Two things in one repo:

1. **Raw nanopubs** of the following predefined types, loaded whole (all four graphs) and kept indefinitely:
   - `gen:Space`
   - `gen:hasRole`
   - `gen:SpaceMemberRole`
   - `gen:RoleInstantiation` (new)

   For backwards compatibility, nanopubs typed with any of the following currently-used properties are also treated as `gen:RoleInstantiation` nanopubs (temporary; to be dropped at a later point). The registry indexes single-triple-assertion nanopubs with their predicate IRI as an additional `npx:hasNanopubType`, so no separate assertion-predicate scan is needed — the standard type-based ingestion path delivers them:

   - `<http://www.wikidata.org/entity/P1344>`
   - `<http://www.wikidata.org/entity/P463>`
   - `<http://www.wikidata.org/entity/P710>`
   - `<http://www.wikidata.org/entity/P823>`
   - `<https://w3id.org/fair/3pff/has-event-assistant>`
   - `<https://w3id.org/fair/3pff/has-event-facilitator>`
   - `<https://w3id.org/fair/3pff/participatedAsFacilitatorAssistantIn>`
   - `<https://w3id.org/fair/3pff/participatedAsImplementerAspirantIn>`
   - `<https://w3id.org/fair/3pff/participatedAsParticipantIn>`
   - `<https://w3id.org/kpxl/gen/terms/hasAdmin>`
   - `<https://w3id.org/kpxl/gen/terms/hasGuest>`
   - `<https://w3id.org/kpxl/gen/terms/hasHost>`
   - `<https://w3id.org/kpxl/gen/terms/hasMaintainer>`
   - `<https://w3id.org/kpxl/gen/terms/hasObserver>`
   - `<https://w3id.org/kpxl/gen/terms/hasProjectLead>`
   - `<https://w3id.org/kpxl/gen/terms/hasTeamMember>`
   - `<https://w3id.org/kpxl/gen/terms/plansToAttend>`

2. **One extraction graph**, `npa:spacesGraph`, holding add-only summary triples for each loaded space-relevant nanopub. No validation happens at this layer — everything that matches a predefined type is written here, load-number-stamped. Invalidations are not summarised here; the materialiser reads the raw `npx:invalidates` triple in the loader's `npa:graph` (see [Invalidations](#invalidations)).

3. **One space-state graph**, `npass:<trustStateHash>_<loadCounterAtBuildStart>`, holding the validated closures under the current trust state (see [Space state graph](#space-state-graph)). Extended incrementally via SPARQL UPDATE driven by load-number deltas; fully rebuilt (into a new graph IRI) on trust-state flip or on the periodic-rebuild signal.

Every extraction uses a dedicated subject IRI per entry — derived from the originating nanopub's artifact code so subjects never collide with user nanopub IRIs, role IRIs, or anything else a nanopub might declare types on. Prefixes:

- `npari:` = `<http://purl.org/nanopub/admin/roleinst/>` — subject for `gen:RoleInstantiation` entries
- `npara:` = `<http://purl.org/nanopub/admin/roleassign/>` — subject for `gen:hasRole` (role-attachment) entries
- `npard:` = `<http://purl.org/nanopub/admin/roledecl/>` — subject for `npa:RoleDeclaration` entries (extracted from `gen:SpaceMemberRole` nanopubs)
- `npadef:` = `<http://purl.org/nanopub/admin/spacedef/>` — subject for `npa:SpaceDefinition` entries (per contributing `gen:Space` nanopub)
- `npasub:` = `<http://purl.org/nanopub/admin/subspace/>` — subject for `npa:SubSpaceDeclaration` entries (one per `(child, parent)` pair from a sub-space-relevant nanopub); validated copies retain the same subject in `npass:<…>`

Each entry carries `npa:viaNanopub <originatingNP>` to link back to the source; the stamped load number goes on that nanopub IRI so all of a nanopub's emitted entries share one stamp:

```turtle
  <thisNP> npa:hasLoadNumber <N> .
```

where `N` is the nanopub-query load counter at extraction time. The `spaces` repo's `npa:graph` also tracks `npa:thisRepo npa:currentLoadCounter <N>` so the materializer knows the current horizon.

In addition, every extraction entry carries a `dct:created` timestamp (prefix `dct:` = `<http://purl.org/dc/terms/>`) copied from the source nanopub's pubinfo `dct:created`, so consumers can sort entries chronologically without a JOIN to the raw nanopub. Matches the pattern already used in admin graphs of other repos.

### Triples added per `gen:Space` nanopub

Prefix: `npas:` = `<http://purl.org/nanopub/admin/space/>`. A space ref `<NPID>_<SPACEIRIHASH>` becomes the IRI `npas:<NPID>_<SPACEIRIHASH>`.

Two entries are emitted. An aggregate `npa:SpaceRef` (one per space ref, space-identity information only — no per-contributor fields, so no provenance-based cleanup needed) and a per-nanopub `npa:SpaceDefinition` that carries every triple specific to this particular contributing nanopub:

```turtle
GRAPH npa:spacesGraph {
  # Aggregate — space-identity; multiple contributing nanopubs reinforce the same triples
  npas:<spaceRef> a npa:SpaceRef ;
                  npa:spaceIri    <spaceIRI> ;
                  npa:rootNanopub <rootNP> ;    # object of gen:hasRootDefinition; <thisNP> if the triple is absent
                  npa:hasIdPrefix <parentPrefix> .  # immediate URL-path parent of <spaceIRI>; see Sub-space relations

  # Per-contributor — one per loaded gen:Space nanopub for this space ref
  npadef:<artifactCode> a npa:SpaceDefinition ;
                        npa:forSpaceRef npas:<spaceRef> ;
                        npa:viaNanopub  <thisNP> ;
                        npx:signedBy    <publishingAgent> ;
                        npa:pubkeyHash  "<pubkeyHash>" ;
                        dct:created     "<timestamp>"^^xsd:dateTime .
}
```

For update nanopubs `<rootNP>` equals the original root (not `<thisNP>`), consistent with the root's own self-referential `gen:hasRootDefinition`. Every contributing nanopub reinforces the same `npa:spaceIri`/`npa:rootNanopub` triples on the aggregate (RDF set semantics).

Because each `npadef:` entry carries `npa:viaNanopub`, invalidating a `gen:Space` nanopub cleans it up via the standard DELETE-on-`npa:viaNanopub` path: signer/pubkey/created for that contributor go away, and the root's trust seed goes with it (see below). The aggregate `npas:<spaceRef>` remains — it's space-identity, not per-contributor.

Trust seeding is per space ref, so in the rootless transition case each declaration becomes its own root and creates its own space ref. Multiple space refs for the same Space IRI are **distinct authority domains** and are deliberately *not* resolved to a canonical one: `dct:created` is publisher-asserted and forgeable, so any earliest- or latest-wins rule hands the IRI to whoever backdates (or out-dates) a rival root. Consumers treat refs sharing an IRI as distinct spaces claiming that IRI and display per ref. See `design-spaceref-isolation.md` for the per-ref authority isolation this implies. (An earlier revision of this paragraph prescribed first-root-wins by earliest `dct:created`; that rule is rejected as hijack-vulnerable.)

For every `gen:Space` nanopub carrying one or more `gen:hasAdmin` triples in its assertion, additionally emit one `gen:RoleInstantiation` entry covering all asserted admins as multi-valued `npa:forAgent`:

```turtle
  npari:<artifactCode> a gen:RoleInstantiation ;
                       npa:forSpace        <spaceIRI> ;
                       npa:inverseProperty gen:hasAdmin ;
                       npa:forAgent        <adminAgent1>, <adminAgent2> ;
                       npa:viaNanopub      <thisNP> ;
                       npx:signedBy        <publishingAgent> ;
                       npa:pubkeyHash      "<pubkeyHash>" ;
                       dct:created         "<timestamp>"^^xsd:dateTime .
```

where `<artifactCode>` is the trusty-URI artifact code of `<thisNP>`.

So admins asserted in any `gen:Space` nanopub (root or update) show up in the same SPARQL pattern consumers use for ordinary admin role instantiations.

If the loaded nanopub is additionally the space's root — detectable by `npa:rootNanopub <thisNP>` on its `npas:<spaceRef>` — also attach the trust-seed admin agents to the `npadef:` entry (not to the aggregate `npas:<spaceRef>`):

```turtle
  npadef:<artifactCode> npa:hasRootAdmin <adminAgent1>, <adminAgent2> .
```

These are the trust seed for the admin closure — trusted by construction because the root's NPID is part of the space ref, so no publisher-agent validation is needed. In the rootless transition case the nanopub is its own root, so the same rule applies and its admins seed the per-declaration space ref.

The seed is anchored to the root NPID, which *is* the space-ref identity, so it must outlive supersession of the root *nanopub*. Updating a space publishes a new revision that `npx:supersedes` the prior root and re-roots to the same ref (`gen:hasRootDefinition`); being a continuation, it carries no `npa:hasRootAdmin` of its own. The materialiser therefore does **not** gate the seed on the root definition's own invalidation — it gates on the space ref still having at least one non-invalidated definition that counts: the root definition, or a later definition signed with its key or by a root admin of the ref (see [Validation rule](#validation-rule), issue #110, and `design-role-revocation.md` §5a). Only retracting *every* such definition of the ref — the ref going dead — drops the seed. A later definition by any other agent keeps nothing alive. (An earlier design gated the seed with the per-`npa:viaNanopub` invalidation filter, which silently unmaterialised the entire role state of any space whose definition had ever been updated.)

If the assertion contains one or more `<spaceIri> gen:isSubSpaceOf <parentIri>` triples for any declared `<spaceIri>` (rooted or transitional), additionally emit one `npa:SubSpaceDeclaration` per `(spaceIri, parentIri)` pair into `npa:spacesGraph`. See [Sub-space relations](#sub-space-relations).

### Triples added per `gen:hasRole` nanopub

All attachments are emitted into `npa:spacesGraph`; validation (publisher must be in the admin closure of the target space) happens in the space-state-graph materialization step.

```turtle
GRAPH npa:spacesGraph {
  npara:<artifactCode> a gen:RoleAssignment ;
                       npa:forSpace    <spaceIRI> ;
                       gen:hasRole     <roleIri> ;
                       npa:viaNanopub  <thisNP> ;
                       npx:signedBy    <publishingAgent> ;
                       npa:pubkeyHash  "<pubkeyHash>" ;
                       dct:created     "<timestamp>"^^xsd:dateTime .
}
```

Prefix: `npx:` = `<http://purl.org/nanopub/x/>`. `npa:forSpace` points to the Space IRI (not the space-ref form), as used in the source nanopub's assertion. The attached `<roleIri>` is the IRI of a role instance defined in some `gen:SpaceMemberRole` nanopub; consumers JOIN against that def for the role's predicates and tier.

A single role (one `gen:SpaceMemberRole` nanopub) may be attached to multiple spaces via separate `gen:hasRole` nanopubs — each attachment is independent, gated by the respective space's admin closure, and produces its own `gen:RoleAssignment` entry.

### Triples added per `gen:SpaceMemberRole` nanopub

Role instances are *embedded* (not introduced) in their defining nanopub, so each one mints a new role IRI. The role-defining triples are summarized into `npa:spacesGraph` as an `npa:RoleDeclaration` entry:

```turtle
GRAPH npa:spacesGraph {
  npard:<artifactCode> a npa:RoleDeclaration ;
                       npa:role               <roleIri> ;
                       npa:hasRoleType        <gen:MaintainerRole | gen:MemberRole | gen:ObserverRole> ;
                       gen:hasRegularProperty <regularPropIRI> ;   # one per occurrence
                       gen:hasInverseProperty <inversePropIRI> ;   # optional, one per occurrence
                       npa:viaNanopub         <thisNP> ;
                       dct:created            "<timestamp>"^^xsd:dateTime .
}
```

Prefix: `gen:` = `<https://w3id.org/kpxl/gen/terms/>`. `npa:role` carries the actual role IRI for consumer JOINs; `npa:hasRoleType` carries the tier class.

The tier value for `npa:hasRoleType` comes from whatever subclass of `gen:SpaceMemberRole` (`gen:MaintainerRole`, `gen:MemberRole`, or `gen:ObserverRole`) the role is typed as in the source assertion. If the assertion declares none, default to `gen:ObserverRole`.

**No publisher-validation gate** — any nanopub with a valid embedded role IRI produces an `npa:RoleDeclaration`. A declaration is inert on its own and only becomes operative once attached to a space via a validated `gen:hasRole` nanopub.

**Embedding must be checked:** only emit these triples if `<roleIri>` starts with `<thisNP>`'s IRI (i.e. the role is genuinely embedded in this nanopub). Otherwise ignore — a role IRI outside the nanopub's namespace is not a valid embedded mint.

Label / name / title / assignment-template pointer stay in the raw assertion; consumers JOIN via `npa:viaNanopub` or by matching the `<roleIri>` directly against the raw assertion graph.

### Triples added per `gen:RoleInstantiation` nanopub

All instantiations are emitted into `npa:spacesGraph`; validation happens in the space-state-graph materialization step.

```turtle
GRAPH npa:spacesGraph {
  npari:<artifactCode> a gen:RoleInstantiation ;
                       npa:forSpace        <spaceIri> ;
                       npa:regularProperty <regularPropIRI> ;   # iff regular direction was used
                       # OR
                       npa:inverseProperty <inversePropIRI> ;   # iff inverse direction was used
                       npa:forAgent        <agent> ;
                       npa:viaNanopub      <thisNP> ;
                       npx:signedBy        <publishingAgent> ;
                       npa:pubkeyHash      "<pubkeyHash>" ;
                       dct:created         "<timestamp>"^^xsd:dateTime .
}
```

Exactly one of `npa:regularProperty` or `npa:inverseProperty` is emitted per instantiation, matching the predicate direction used in the source nanopub's assertion. Consumers JOIN through the corresponding `npa:RoleDeclaration` (via `gen:hasRegularProperty` / `gen:hasInverseProperty`) to resolve the role IRI and tier.

**Custom (unclassified) predicates.** The extractor knows the direction only of `gen:hasAdmin` and the backcompat predicates. A role declared via a `gen:SpaceMemberRole` nanopub may use any predicate (e.g. `gen:hasMaintainer`), whose direction lives in that declaration — a different nanopub the per-nanopub extractor can't see. For a nanopub *explicitly* typed `gen:RoleInstantiation` whose assertion predicate isn't classifiable, the extractor emits a **neutral** binding instead of dropping it: it records the raw triple endpoints without committing to a direction, with a predicate-discriminated subject (`npari:<artifactCode>_<predHash>`):

```turtle
GRAPH npa:spacesGraph {
  npari:<artifactCode>_<predHash> a gen:RoleInstantiation ;
                       npa:rolePredicate   <predIRI> ;   # the raw assertion predicate
                       npa:bindingSubject  <subj> ;       # raw assertion subject
                       npa:bindingObject   <obj> ;        # raw assertion object
                       npa:viaNanopub      <thisNP> ;
                       npa:pubkeyHash      "<pubkeyHash>" ;
                       dct:created         "<timestamp>"^^xsd:dateTime .
}
```

The materializer resolves these at tier time: it joins `npa:rolePredicate` against the tier-pinned `npa:RoleDeclaration` attached to the space, and the matched `gen:hasInverseProperty` / `gen:hasRegularProperty` fixes both the direction and which raw endpoint is the space vs. the agent (INVERSE = `<space> pred <agent>`; REGULAR = `<agent> pred <space>`). The materialized space-state row is identical to a pre-classified grant — it carries the resolved `npa:inverseProperty` / `npa:regularProperty`, so read-side queries need no special case. (Gating emission on the explicit type avoids minting inert entries for incidental IRI-valued triples in nanopubs that only matched via a backcompat predicate.)

### Triples added per `gen:isSubSpaceOf` nanopub

Single-triple-assertion dispatch picks up nanopubs whose assertion uses `gen:isSubSpaceOf` as the predicate (the predicate IRI surfaces in the nanopub's type set, the same trick that catches the 14 backcompat role predicates). Every `<childIri> gen:isSubSpaceOf <parentIri>` triple in the assertion emits one `npa:SubSpaceDeclaration` entry — same shape as the embedded path in `gen:Space` extraction. Multi-triple assertions are allowed; one entry per `(child, parent)` pair. Full schema and validation rule live in [Sub-space relations](#sub-space-relations).

### Invalidations

No extraction entry is emitted for invalidations. The materialiser instead reads the raw `npx:invalidates` triple that `NanopubLoader` writes into `npa:graph` for the invalidator's nanopub (covering `npx:invalidates`, `npx:retracts`, and `npx:supersedes` — the loader normalises all three onto `npx:invalidates`). That triple is reliable in both load orderings.

`NanopubLoader` runs `loadToSpacesRepo` for any nanopub that carries its own space-relevant extraction triples. Invalidators of space-relevant nanopubs are propagated to the spaces repo symmetrically — keeping the materialiser's invalidation join (`?invNp npx:invalidates ?np` plus `?invNp npa:hasLoadNumber ?ln` in `npa:graph`) populated regardless of load order, without polluting the repo with retractors of unrelated nanopubs (e.g. template-version supersedes chains):
- **Forward order** (target loaded before retractor): `loadInvalidateStatements`, while reading the target's `npx:hasNanopubType` from the meta repo to fan the retractor out into the target's per-type repos, also checks those types against `SpacesExtractor.TRIGGER_TYPES`. If any matches, the retractor's full content is loaded into the spaces repo too.
- **Reverse order** (retractor loaded before target): when this nanopub is space-relevant and `getInvalidatingStatements` returned prior retractors, `loadInvalidatorIntoSpacesRepo` reads each retractor's content from its per-pubkey repo and re-loads it into the spaces repo. This is the spaces-repo counterpart to `loadInvalidatorIntoTypeRepos` (PR #103).

`SpacesExtractor.TRIGGER_TYPES` is the union of the trigger IRIs the per-shape extractors dispatch on (`gen:Space`, `gen:hasRole`, `gen:SpaceMemberRole`, `gen:RoleInstantiation`, `gen:isSubSpaceOf`, `gen:MaintainedResource`, `gen:isMaintainedBy`, plus the 14 backcompat role predicates) — the loader's invalidation propagation checks against this constant so its definition of "space-relevant" doesn't drift from the extractor's.

In the spaces repo the triples appear in `NPA.GRAPH` (loader meta), alongside the invalidator's `npa:hasLoadNumber` stamp:

```turtle
GRAPH npa:graph {
  <invalidatingNP> npx:invalidates   <invalidatedNP> ;
                   npa:hasLoadNumber <N> .
}
```

Second-order invalidations are ignored — an invalidation whose target is itself already invalidated has no effect.

## Space state graph

A single space-state graph (prefix `npass:` = `<http://purl.org/nanopub/admin/spacestate/>`) holds the current validated state. Its IRI is:

```
npass:<trustStateHash>_<loadCounterAtBuildStart>
```

Underscore-joined, human-decodable by splitting on `_` (same shape as the `<NPID>_<SPACEIRIHASH>` space-ref form). `<loadCounterAtBuildStart>` is the value of `npa:thisRepo npa:currentLoadCounter` captured when this particular full build kicked off — so incremental cycles within the graph leave the name unchanged; only a full build (trust-state flip or periodic rebuild — see below) mints a new graph IRI.

Current-state pointer in `npa:graph`:

```turtle
GRAPH npa:graph {
  npa:thisRepo npa:hasCurrentSpaceState npass:<trustStateHash>_<loadCounterAtBuildStart> .
}
```

The graph contains two parts:

1. **Mirrored trust state** — copy of the trust-approved `(agent, pubkey)` rows from `npat:<trustStateHash>`, inline. "Trust-approved" means `npa:trustStatus` ∈ `{npa:loaded, npa:capped, npa:toLoad}` (the positive set per [design-trust-state-repos.md](design-trust-state-repos.md); `npa:contested`, `npa:skipped`, and the transient statuses are distinct values of the same `npa:trustStatus` predicate and are excluded automatically). Inline rather than federated so per-tier UPDATEs join purely locally.
2. **Validated closures** — `gen:RoleInstantiation` and `gen:RoleAssignment` entries copied over from `npa:spacesGraph` once they pass tier validation, one per validated nanopub. Each entry keeps its `npari:` / `npara:` subject IRI and carries `npa:viaNanopub <originatingNP>`, so invalidation cleanup matches entries by their originating nanopub.

Progress counter for incremental updates, stored inside the state graph itself so it drops atomically with `DROP GRAPH npass:<oldId>`:

```turtle
GRAPH npass:<trustStateHash>_<loadCounterAtBuildStart> {
  npass:<trustStateHash>_<loadCounterAtBuildStart> npa:processedUpTo <N> .
}
```

`<N>` starts at `<loadCounterAtBuildStart>` and is bumped by incremental cycles.

### Validation rule

All tier checks resolve the publisher via `(agent, pubkey)` pairs in the mirrored rows — i.e. the signing key on the extraction (`npa:pubkeyHash`) must match an `npa:AccountState` whose `npa:agent` is the publishing agent. `npx:signedBy` is informational only (self-declared from pubinfo) and never decides validity.

A RoleInstantiation is admitted into the validated state graph iff *any* of the per-tier evidence paths in [Role types](#role-types) is satisfied. The materializer iterates the candidate paths from highest tier downward — admin first, then maintainer / member sub-tiers, then observer sub-tiers (admin / maintainer / member / self) — to fixed point. Dedup filters in each tier's INSERT prevent the same RI being inserted twice when multiple paths would have qualified it.

Since the registry's trust calculation flags any pubkey that claims multiple agents as `npa:contested` (and contested rows are not in the mirrored set), a trust-approved pubkey in `npass:<ts>` resolves to exactly one agent. No multi-agent ambiguity to handle at validation time.

**Invalidation filter (applies to every read from `npa:spacesGraph`).** Tier INSERTs, the admin-seed query, and `gen:hasRole` attachment validation all add:

```sparql
FILTER NOT EXISTS {
  GRAPH npa:graph { ?_inv_np npx:invalidates ?np . }
}
```

where `?np` is the source nanopub of the candidate being considered (`?entry npa:viaNanopub ?np`). `npa:spacesGraph` itself remains purely add-only — the materialiser doesn't write invalidation records there; it reads the raw `npx:invalidates` triple in `npa:graph`, which the loader maintains symmetrically in both load orderings. Covers the out-of-order case where an invalidation lands before its target.

The **admin seed** is the exception: it is *not* filtered on the seed definition's own `npa:viaNanopub`. The `npa:hasRootAdmin` seed is anchored to the immutable space-ref identity, so it must survive supersession of the root nanopub by a continuation revision (issue #110). Instead the seed gates on the space ref still being alive — i.e. some definition of the same ref that counts (the root definition, or a later one signed with its key or by a root admin) is non-invalidated. The snippet below shows the liveness part only; `liveCountingDefinitionBlock` in `AuthorityResolver` adds the signer condition:

```sparql
FILTER EXISTS {
  GRAPH npa:spacesGraph {
    ?liveDef a npa:SpaceDefinition ; npa:forSpaceRef ?spaceRef ; npa:viaNanopub ?liveNp .
  }
  FILTER NOT EXISTS { GRAPH npa:graph { ?_inv_liveNp npx:invalidates ?liveNp . } }
}
```

A fully-retracted ref (every definition invalidated) has no live definition, so the `FILTER EXISTS` fails and the seed correctly disappears. The candidate-side admin `RoleInstantiation` is still filtered by the per-`?np` invalidation rule above (and its `npa:pubkeyHash` must still resolve to the seeded root admin), so a superseding party cannot seed themselves — only re-affirm the founding admin.

### Mirror step

Executed in Java by `AuthorityResolver`, not via SPARQL SERVICE. Open a `RepositoryConnection` on each side; read trust-approved account-state rows from `npat:<trustStateHash>` in the `trust` repo; write the filtered rows into the new `npass:<trustStateHash>_<loadCounterAtBuildStart>` graph in the `spaces` repo, inside one spaces-side transaction:

```java
try (var trustConn = trustRepo.getConnection();
     var spacesConn = spacesRepo.getConnection()) {
    spacesConn.begin();
    try (var rows = trustConn.getStatements(null, NPA.TRUST_STATUS, null, trustStateIri)) {
        for (Statement s : rows) {
            if (!APPROVED_SET.contains(s.getObject())) continue;  // {npa:loaded, npa:capped, npa:toLoad}
            // copy (?accountState a npa:AccountState; npa:agent ...; npa:pubkey ...;
            //       npa:trustStatus ?status) into npass:<trustStateHash>_<loadCounterAtBuildStart>
        }
    }
    spacesConn.commit();
}
```

Keeps the spaces-repo transaction local, avoids SERVICE fragility, and matches the existing `TrustStateLoader` pattern (also Java-side cross-source copy).

### Pending-account mirror (issue #195)

A second, additive mirror step. The trust snapshot only contains accounts the trust
traversal reached, so a newcomer who published an introduction but has not been endorsed
yet has no row at all — and every self-signed path resolves the publisher through such a
row. The consequence was that a self-signed observer role never materialized (invisible in
participant lists) and the user's own view displays were filtered off their profile page.

`AuthorityResolver.mirrorPendingAccounts` reads introduction nanopubs from `npa:graph` of
the **`meta`** repo (`npa:isIntroductionOf`, `npa:declaresPubkey`,
`npa:hasValidSignatureForPublicKeyHash`, `npa:hasLoadNumber` — the registry distributes
introductions from unknown pubkeys too when optional load is on, which is why the data is
there) and writes one row per accepted `(agent, pubkey)` pair:

```
<npaa:…> a npa:PendingAccountState ;
         npa:agent       <agent> ;
         npa:pubkey      "<pubkeyHash>" ;
         npa:trustStatus npa:seen ;
         npa:viaNanopub  <introNp> .
```

`npa:pubkey` holds the **hash**, exactly as it does on mirrored approved rows — it is joined
against `npa:pubkeyHash` in the extraction graph and against
`npa:hasValidSignatureForPublicKeyHash` in read queries. The full key is only used to check
that the declaration is authoritative.

Acceptance rules:

- **Authoritative introductions only** — the declared key must be the key that signed the
  introduction (`SHA256(?pubkey) = ?pkh`). Co-declared keys of a multi-key introduction are
  deliberately not mirrored.
- **Self-retraction honoured** — the same publisher-matched `npx:invalidates` gate the
  tiers use (issue #112); a foreign key cannot retract someone else's introduction.
- **Approved agents are skipped** — an agent that already has an approved `AccountState`
  row is left alone, so a rogue introduction cannot pollute an approved user's page.
- **Approved pubkeys are skipped** — an approved key cannot be re-bound to a second
  identity.

#### Why a distinct class, not `npa:AccountState`

The `AccountState` row *is* the pubkey→agent identity binding. Every authority join in
`AuthorityResolver` (`PUBLISHER_IS_ADMIN`, `publisherIsTieredRole`, `adminTierUpdate`, the
`revoker*` blocks — ~18 sites) resolves `?pkh → ?publisher` through one and then pairs it
with a `RoleInstantiation` keyed on the **agent**. Since a role granted by an approved
admin materializes for an assignee who has no approved account of their own, agents can and
do hold authority without an `AccountState` row — 43 of them on the production fleet when
this was written (3 admins, 8 maintainers, 38 members), plus 3 `npa:hasRootAdmin` agents.

Emitting pending rows as bare `AccountState` would therefore let anyone bind their own key
to such an agent by publishing a self-asserted introduction, and act with that agent's
authority — up to a full space takeover through the root-admin seed. Restricting the mirror
to agents with no approved account does *not* close that, because those agents have no
approved account by construction. The distinct class fails closed at every join site,
including published queries that cannot be retrofitted after deployment.

The only consumer that opts in is the observer tier's `PUBLISHER_IS_SELF_PENDING` pass
(`observer(self,pending)`), which is safe because observer roles are self-assignable by the
tier model and `?agent` is already bound by the instantiation — it can never bind a pending
key to a *different* agent. Rows materialized through it carry `npa:trustStatus npa:seen`
so read queries can render them as pending with a one-triple `OPTIONAL`. The published
`get-view-displays` query gains a matching display-only self-arm
(`doc/queries/get-view-displays.rq`).

#### Watermark and lifecycle

The step runs on every full build (from scratch) and on every incremental cycle, bounded by
`npa:pendingScannedUpTo` — a watermark over the **meta** repo's load numbers, kept separate
from `processedUpTo` because it counts a different repo's counter. Absent means "never
scanned", so an instance upgraded onto an older graph does one full scan on its next cycle;
no re-ingest is needed. When the step adds rows, the cycle's late-arrival sweep is
triggered, so an introduction and the self-signed role it enables can land together.

Failure is soft: a `meta` read that fails logs a warning, leaves the watermark alone and
lets the cycle continue — pending rows are additive and confer no authority, so losing a
pass costs visibility, not correctness. This is the opposite call from the trust mirror,
where a failed read must abort the build.

Approval needs no cleanup pass: it flips the trust-state hash, which makes `tick()` run a
full build that re-derives everything from scratch, stops mirroring the now-approved
account, and therefore also drops any role that had materialized through its pending row.
That is what makes the residual spoofing risk self-healing — a rogue introduction claiming a
not-yet-approved agent can surface observer roles and view displays on that agent's page
(display-only, flagged pending), and it disappears the moment the real account is approved.

The step can be disabled with `NANOPUB_QUERY_ENABLE_PENDING_ACCOUNTS=false`, which restores
the pre-#195 behaviour.

## Update flow

Incremental and add-only at the raw layer; incremental at the space-state layer too, with full rebuild on trust-state flips *and* on periodic rebuild triggers (see [Periodic full rebuild](#periodic-full-rebuild)). All full rebuilds run in parallel with reads by writing to a brand-new graph and flipping the pointer atomically.

### Full build

Triggered by (a) a trust-state flip (the trust repo's `npa:hasCurrentTrustState` changes), or (b) the periodic-rebuild flag being set. Sequence:

1. Capture `M = currentLoadCounter` and `T = currentTrustStateHash`. The new graph's IRI is `npass:<T>_<M>`.
2. Mirror the trust-approved rows (see [Mirror step](#mirror-step)) from `npat:<T>` into the fresh `npass:<T>_<M>` graph.
3. Run the per-tier UPDATE loops from scratch on `npass:<T>_<M>`:
   - **Admin**: first mark the signer of each root definition as a root admin where the definition does not name them, and give them an admin row (`design-role-revocation.md` §5a); then seed from `npadef:<…> npa:hasRootAdmin` (root-definition trust seeds); fixed-point INSERT every `gen:RoleInstantiation` with `npa:inverseProperty gen:hasAdmin` whose `npa:pubkeyHash` resolves (via the mirrored rows) to an agent already in the admin set for that space.
   - **`gen:hasRole` validation**: INSERT every `gen:RoleAssignment` whose publisher is in the admin set of the target space. These validated attachments define which role predicates are active per space.
   - **Maintainer**: INSERT every `gen:RoleInstantiation` whose predicate is the `gen:hasRegularProperty` (or `gen:hasInverseProperty`) of an `npa:RoleDeclaration` with `npa:hasRoleType gen:MaintainerRole` attached to the target space, and whose publisher is in the admin set (or existing maintainer set). Fixed-point.
   - **Member / Observer**: same pattern, tiered publisher constraints. Observer additionally accepts **self-evidence**: the instantiation's `(npa:pubkeyHash, npa:forAgent)` pair matches an `npa:AccountState` in the mirrored rows — meaning the publisher truly is the assignee under the current trust state.
4. Set `processedUpTo` to `M` inside the new graph.
5. Flip `npa:thisRepo npa:hasCurrentSpaceState` to `npass:<T>_<M>`.
6. `DROP GRAPH npass:<previousId>` and clear `npa:needsFullRebuild` if set.

Concurrency: readers keep hitting the old graph (via the pointer) throughout steps 1–4; they only see the new graph after step 5. Incremental cycles can keep running on the old graph during the build — their work is discarded when the pointer flips, but the first incremental cycle on the new graph picks up `(M, currentLoadCounter]` and extends it.

### Incremental update (same trust state, new raw activity)

Triggered by a space-relevant nanopub load or invalidation (which bumps `currentLoadCounter`). Runs as a single cycle bounded by `(processedUpTo, currentLoadCounter]`. In the SPARQL sketches below, `<ts>` stands for the current space-state graph IRI (resolved via `npa:hasCurrentSpaceState` at cycle start).

1. Apply invalidation DELETEs — for each `npx:invalidates` triple whose invalidator landed in the current delta window, remove the space-state entry whose `npa:viaNanopub` points at the invalidated nanopub:
   ```sparql
   DELETE { GRAPH npass:<ts> { ?entry ?p ?o . } }
   WHERE {
     GRAPH npass:<ts> {
       ?entry npa:viaNanopub ?invalidatedNP ;
              ?p ?o .
     }
     GRAPH npa:graph {
       ?invalidatingNP npx:invalidates   ?invalidatedNP ;
                       npa:hasLoadNumber ?ln .
       FILTER (?ln > ?lastProcessed)
     }
   }
   ```
2. Apply the tier INSERTs in the same order as the full build — admin → `gen:hasRole` validation → maintainer → member → observer. Each INSERT joins the candidate extraction entry to its originating nanopub's load number via `npa:viaNanopub` and filters by `FILTER(?ln > ?lastProcessed)`, plus a `FILTER NOT EXISTS` against the current space-state contents. Iterate to fixed point within the cycle. Sketch (admin tier):
   ```sparql
   INSERT { GRAPH npass:<ts> { ?ri a gen:RoleInstantiation ;
                                   npa:forSpace ?space ;
                                   npa:forAgent ?agent ;
                                   npa:viaNanopub ?np . } }
   WHERE {
     GRAPH npa:spacesGraph {
       ?ri a gen:RoleInstantiation ;
           npa:forSpace        ?space ;
           npa:inverseProperty gen:hasAdmin ;
           npa:forAgent        ?agent ;
           npa:pubkeyHash      ?pkh ;
           npa:viaNanopub      ?np .
       ?np npa:hasLoadNumber ?ln .
       FILTER (?ln > ?lastProcessed)
     }
     # Invalidation filter (per Validation rule) — outside the GRAPH block so the
     # planner defers it until ?np is bound (see invalidationFilter() in code).
     FILTER NOT EXISTS { GRAPH npa:graph { ?_inv_np npx:invalidates ?np . } }
     # Authority evidence: publisher resolves to an existing admin of ?space
     GRAPH npass:<ts> {
       ?acct a npa:AccountState ;
             npa:agent  ?publisher ;
             npa:pubkey ?pkh .
       {
         # Seed: a root-definition entry's hasRootAdmin for this space. Gated on the
         # space ref still being alive (NOT on ?def's own invalidation) so the seed
         # survives supersession of the root nanopub by a continuation — issue #110.
         GRAPH npa:spacesGraph {
           ?def a npa:SpaceDefinition ;
                npa:forSpaceRef ?spaceRef ;
                npa:hasRootAdmin ?publisher .
           ?spaceRef npa:spaceIri ?space .
         }
         FILTER EXISTS {
           GRAPH npa:spacesGraph {
             ?liveDef a npa:SpaceDefinition ; npa:forSpaceRef ?spaceRef ; npa:viaNanopub ?liveNp .
           }
           FILTER NOT EXISTS { GRAPH npa:graph { ?_inv_liveNp npx:invalidates ?liveNp . } }
         }
       }
       UNION
       { ?prev a gen:RoleInstantiation ;
               npa:forSpace ?space ;
               npa:inverseProperty gen:hasAdmin ;
               npa:forAgent ?publisher . }                        # closed-over
     }
     FILTER NOT EXISTS { GRAPH npass:<ts> {
       ?ri a gen:RoleInstantiation ; npa:forSpace ?space ; npa:forAgent ?agent .
     } }
   }
   ```
   The admin seed itself carries no load-number or invalidation filter on the seed definition (it is re-evaluated every cycle and gated only on the space ref being alive, per [Validation rule](#validation-rule)); the delta filter `?np npa:hasLoadNumber ?ln. FILTER(?ln > ?lastProcessed)` applies to the candidate admin `RoleInstantiation`'s source `?np`, so a seed contributes work only when a matching instantiation lands in the window. Maintainer / member / observer tiers follow the same shape: join `?entry npa:viaNanopub ?np. ?np npa:hasLoadNumber ?ln. FILTER(?ln > ?lastProcessed)`, swap the tier-specific publisher constraints.
3. Bump `processedUpTo` to the max load number consumed.

**Late-arrival handling.** A candidate whose enabling structural event (admin grant, `gen:hasRole` attachment, or `npa:RoleDeclaration`) hasn't happened yet at its own load-time gets filtered by `FILTER(?ln > ?lastProcessed)` and is never retried via delta-only scans. Rule: if a cycle's INSERTs add any new admin grant, validated attachment, or role declaration, immediately re-run the *downstream* tier INSERTs without the load-number filter on the candidate side (keeping only `FILTER NOT EXISTS` dedup). This catches candidates that landed before their enabler, at the cost of a full-scan pass on cycles with structural changes. Pure instantiation-add cycles stay on the fast delta path.

The admin tier has enablers of its own, and so has a late pass of its own before that sweep: an admin grant can be loaded before the space definition that names its signer as a root admin, or before the grant that made its signer an admin. If a cycle adds an admin or a space definition arrives, the admin tier is re-run without the load-number filter. The sweep is also triggered by a new space definition, a new maintainer and a new member, because a maintainer gives effect to member grants they signed before, and a member to observer grants. With these, a sequence of cycles over records that take nothing away recognizes the same role holders as a full build over the same records, in any load order.

Loader and materializer decouple: the loader keeps appending raw triples with incrementing load numbers, the materializer processes deltas in small cycles. No global CLEAR.

Triggers coalesce into a pending-cycle flag (distinct from `npa:needsFullRebuild`); if a trigger arrives mid-cycle, the flag re-fires and another cycle runs after commit.

### Revocation semantics

Sticky and non-cascading: invalidating a grant removes only the derivation keyed on that nanopub. Other grants to the same agent persist. Second-order invalidations are ignored.

Invalidating a `gen:SpaceMemberRole` nanopub removes its `npa:RoleDeclaration` from `npass:<ts>` via the standard per-`npa:viaNanopub` DELETE. Previously-derived instantiations under that role stay (sticky); new instantiations can no longer be derived because either the JOIN against `npa:RoleDeclaration` fails (at full rebuild, when the declaration-reading query applies the invalidation filter) or the filter directly excludes instantiations whose source was retracted.

`npa:spacesGraph` stays purely add-only: nothing is rewritten or deleted in this graph at materialiser time. Invalidations live as raw `npx:invalidates` triples in `npa:graph` (written by the loader) and are joined in via the invalidation filter on every extraction-graph read (per [Validation rule](#validation-rule)). Cleanup of validated state happens only in `npass:<ts>` (DELETE-on-viaNanopub).

### Trust-state flip always means full rebuild

Load-number incremental only applies *within* a trust state. A flip changes which pubkeys map to which agents, invalidating all derivations. The full-build procedure above handles it: new `npass:<newT>_<M>` graph, pointer flip, drop old.

### Periodic full rebuild

Incremental updates cover pure addition cleanly, but invalidations of *structural* derivations (admin grants, validated `gen:hasRole` attachments, role declarations) leave sticky downstream entries in the current space-state graph that would only be re-evaluated on a from-scratch rebuild. To bound that staleness without cascading-DELETE complexity, a flag + periodic worker:

- Flag triple in `npa:graph`: `npa:thisRepo npa:needsFullRebuild true`.
- The incremental cycle sets the flag whenever it DELETEs a structural derivation:
  - any admin-tier `gen:RoleInstantiation` (publisher lost admin status),
  - any `gen:RoleAssignment` attachment (a role was detached from a space),
  - any `npa:RoleDeclaration` (a role definition was retracted).
  
  Invalidations that only remove leaf derivations (non-admin tier instantiations) don't set the flag.
- A periodic worker (configurable interval, default in the 5–15 min range, roughly aligned with trust-state-flip cadence) checks the flag. If set: run the full-build procedure above (same trust state, fresh `npass:<T>_<M>` with `M = currentLoadCounter`), flip the pointer, drop the old graph, clear the flag.

Readers are never blocked: during the worker's build the pointer still references the previous graph; the swap is atomic. Wasted incremental work during the rebuild is bounded by rebuild duration.

### Operational details

**Flag-setting for `npa:needsFullRebuild`.** Run the invalidation step as three separate DELETE sub-queries, one per structural kind (admin-tier `gen:RoleInstantiation`, `gen:RoleAssignment`, `npa:RoleDeclaration`). Precede each with an `ASK` using the same WHERE clause; if the ASK is true, set `npa:needsFullRebuild true` in `npa:graph` after the DELETE commits. Leaf-tier instantiation DELETEs do not set the flag.

**Rebuild serialization.** All full rebuilds (trust-state flip, periodic flag) run one at a time under a single materializer mutex. A trigger arriving during a build is coalesced: it either waits for the in-progress rebuild to commit or re-fires afterward.

**Crash recovery.** On startup, the materializer drops any `npass:*` graph that `npa:hasCurrentSpaceState` does not point at. Orphan graphs from interrupted builds are cleaned without manual intervention.

**Load-counter invariant.** `npa:thisRepo npa:currentLoadCounter` is expected to persist monotonically across process restarts (nanopub-query guarantees this today); `processedUpTo` values rely on it. If the invariant ever breaks, incremental cycles may skip deltas silently.

**Trust-state flip detection.** The materializer reads `npa:thisRepo npa:hasCurrentTrustState` in the `trust` repo at each rebuild-worker wakeup. A changed hash triggers the full-build path; no dedicated notification channel is needed.

## Sub-space relations

A sub-space link is an n-to-n parent/child relation between two spaces, declared via `gen:isSubSpaceOf` (child → parent direction). A space may have multiple super-spaces and multiple sub-spaces.

### Declaration paths

Predicate: `gen:isSubSpaceOf` (in the `gen:` namespace alongside other space terms). Two paths produce the same `npa:SubSpaceDeclaration` extraction entry; downstream rules don't distinguish them:

1. **Embedded** in a `gen:Space` nanopub — `<thisSpaceIri> gen:isSubSpaceOf <parentSpaceIri>` triple in the assertion. One declaration per parent.
2. **Standalone** `gen:isSubSpaceOf` nanopub — `<childIri> gen:isSubSpaceOf <parentIri>` triple(s) in the assertion. The single-triple-assertion type dispatch catches the predicate; multi-triple assertions are allowed and each pair emits its own declaration.

### Extraction entry (in `npa:spacesGraph`)

```turtle
GRAPH npa:spacesGraph {
  npasub:<artifactCode>_<parentHash> a npa:SubSpaceDeclaration ;
                                     npa:childSpace  <childSpaceIri> ;
                                     npa:parentSpace <parentSpaceIri> ;
                                     npa:viaNanopub  <thisNP> ;
                                     npx:signedBy    <publishingAgent> ;
                                     npa:pubkeyHash  "<pubkeyHash>" ;
                                     dct:created     "<timestamp>"^^xsd:dateTime .
}
```

`<parentHash> = Utils.createHash(<parentSpaceIri>)` so a single nanopub declaring multiple parents (or, in the standalone path, multiple `(child, parent)` pairs) mints distinct subjects without collision.

### Authority rule

A `(child, parent)` link enters `npass:<…>` iff *an admin of the child* and *an admin of the parent* have together attested to it. Two satisfaction modes:

- **Mode A — single declaration** by a publisher who is admin of both child and parent at materialization time: one `npa:SubSpaceDeclaration` whose `npa:pubkeyHash` resolves (via the mirrored `AccountState` rows) to an agent in both admin closures.
- **Mode B — two declarations** for the same `(child, parent)` pair, in any combination of paths and any order: a child-side admin's declaration plus a parent-side admin's declaration. Each declaration is inert on its own; the link is admitted when both exist and neither is invalidated.

Admit-pass UPDATE (sketch, runs after the admin closure has settled in the per-tier loop). Validated declarations are copied into `npass:<…>` keeping their `npasub:` subject, matching how `RoleAssignment` and `RoleInstantiation` entries are handled — one row per source declaration, no separate link type:

```sparql
INSERT { GRAPH npass:<ts> {
  ?d a npa:SubSpaceDeclaration ;
     npa:childSpace  ?child ;
     npa:parentSpace ?parent ;
     npa:viaNanopub  ?d_np .
} }
WHERE {
  GRAPH npa:spacesGraph {
    ?d a npa:SubSpaceDeclaration ;
       npa:childSpace ?child ;
       npa:parentSpace ?parent ;
       npa:pubkeyHash ?pkh ;
       npa:viaNanopub ?d_np .
  }
  FILTER NOT EXISTS { GRAPH npa:graph { ?_inv_d_np npx:invalidates ?d_np . } }
  GRAPH npass:<ts> {
    ?acct a npa:AccountState ; npa:agent ?publisher ; npa:pubkey ?pkh .
  }

  {  # Mode A — publisher is admin of both child and parent
    FILTER EXISTS { GRAPH npass:<ts> {
      ?riC a gen:RoleInstantiation ; npa:inverseProperty gen:hasAdmin ;
           npa:forSpace ?child  ; npa:forAgent ?publisher .
    } }
    FILTER EXISTS { GRAPH npass:<ts> {
      ?riP a gen:RoleInstantiation ; npa:inverseProperty gen:hasAdmin ;
           npa:forSpace ?parent ; npa:forAgent ?publisher .
    } }
  } UNION {  # Mode B — second declaration for the same pair, jointly covering both admin sides
    GRAPH npa:spacesGraph {
      ?d2 a npa:SubSpaceDeclaration ;
          npa:childSpace ?child ;
          npa:parentSpace ?parent ;
          npa:pubkeyHash ?pkh2 ;
          npa:viaNanopub ?d_np2 .
      FILTER (?d_np2 != ?d_np)
    }
    FILTER NOT EXISTS { GRAPH npa:graph { ?_inv_d_np2 npx:invalidates ?d_np2 . } }
    GRAPH npass:<ts> {
      ?acct2 a npa:AccountState ; npa:agent ?publisher2 ; npa:pubkey ?pkh2 .
    }
    # Between {publisher, publisher2}, both admin sides are covered.
    FILTER EXISTS { GRAPH npass:<ts> {
      ?riA a gen:RoleInstantiation ; npa:inverseProperty gen:hasAdmin ;
           npa:forSpace ?child .
      { ?riA npa:forAgent ?publisher . } UNION { ?riA npa:forAgent ?publisher2 . }
    } }
    FILTER EXISTS { GRAPH npass:<ts> {
      ?riB a gen:RoleInstantiation ; npa:inverseProperty gen:hasAdmin ;
           npa:forSpace ?parent .
      { ?riB npa:forAgent ?publisher . } UNION { ?riB npa:forAgent ?publisher2 . }
    } }
  }

  FILTER NOT EXISTS { GRAPH npass:<ts> {
    ?d a npa:SubSpaceDeclaration .
  } }
}
```

Mode B produces *two* rows in the state graph (one per declaration); both share the same `(child, parent)` and mutually validated each other. Consumers use `EXISTS` / `DISTINCT` to ask "does any validated declaration for this pair exist?" — the same shape they already use for role tiers.

Per-`viaNanopub` DELETE during invalidation works uniformly: dropping one Mode-B declaration leaves the other in place, but the admit-pass re-runs on the remaining one and finds it no longer has a co-declaration to validate against, so the surviving row's existence check fails and it comes down too.

For consumer convenience the admit pass also emits both directions on the Space IRIs themselves, with `FILTER NOT EXISTS` dedup so Mode B doesn't produce duplicate triples:

```turtle
GRAPH npass:<ts> {
  <child>  npa:isSubSpaceOf <parent> .
  <parent> npa:hasSubSpace  <child>  .
}
```

### URL-prefix fallback (for spaces with no explicit declaration)

For every loaded `gen:Space` nanopub, the extractor emits one `npa:hasIdPrefix` triple on the `npa:SpaceRef` aggregate, naming the **immediate** URL-path parent of the Space IRI. For `<https://example.org/a/b/c/space>`:

```turtle
npas:<spaceRef> npa:hasIdPrefix <https://example.org/a/b/c> .
```

Computation: normalise the Space IRI (strip query, fragment, trailing `/`), then drop the last path segment after the `://`. Direct-parent-only — matches Nanodash's existing `SpaceRepository.findSubspaces(...)` URL-regex behaviour. Multi-level descendants are reachable via SPARQL property paths (`<ancestor> npa:hasSubSpace+ ?descendant`) at consumer query time as long as the intermediate Spaces exist. Identity-derived, so reinforced (RDF set semantics) by every contributor.

The fallback admit pass runs in `npass:<…>` *after* the explicit-declaration admit pass. Fallback edges are emitted directly as `<child> npa:isSubSpaceOf <parent>` / `<parent> npa:hasSubSpace <child>` triples on the Space IRIs, tagged on the relationship via a reified `npa:derivedSubSpaceLink` row so consumers can hide them:

```sparql
INSERT { GRAPH npass:<ts> {
  <child>  npa:isSubSpaceOf <parent> .
  <parent> npa:hasSubSpace  <child>  .
  ?tagIri a npa:DerivedSubSpaceLink ;
          npa:childSpace ?child ;
          npa:parentSpace ?parent ;
          npa:derivationKind npa:byUrlPrefix .
} }
WHERE {
  GRAPH npa:spacesGraph {
    ?childRef  npa:spaceIri ?child ;
               npa:hasIdPrefix ?parent .
    ?parentRef npa:spaceIri ?parent .
    # Authority (issue #296): the key of the child's root definition ...
    ?childRef npa:rootNanopub ?childRootNp .
    ?childRootDef a npa:SpaceDefinition ;
                  npa:forSpaceRef ?childRef ;
                  npa:viaNanopub  ?childRootNp ;
                  npa:pubkeyHash  ?childRootPkh .
  }
  # ... is approved for an admin of the parent ref.
  FILTER EXISTS {
    GRAPH npass:<ts> {
      ?acct a npa:AccountState ; npa:pubkey ?childRootPkh ; npa:agent ?childSigner .
      ?adminRI a gen:RoleInstantiation ;
               npa:forSpaceRef ?parentRef ;
               npa:inverseProperty gen:hasAdmin ;
               npa:forAgent ?childSigner .
    }
  }
  # Suppress fallback for any child that already has a validated declaration in
  # npass:<…>. We check against the validated rows (not raw extraction-graph
  # declarations) so an unapproved or in-flight Mode B declaration doesn't
  # silently hide both the URL-prefix fallback and the (still-invalid) explicit
  # relation. Run order matters: the explicit-declaration admit pass must commit
  # first so this NOT EXISTS sees the validated set.
  FILTER NOT EXISTS {
    GRAPH npass:<ts> {
      ?d a npa:SubSpaceDeclaration ; npa:childSpace ?child .
    }
  }
  BIND(IRI(CONCAT("http://purl.org/nanopub/admin/derivedlink/",
                  MD5(CONCAT(STR(?child), "|", STR(?parent))))) AS ?tagIri)
}
```

Suppression is **per child, all-or-nothing**: any single validated declaration on a child suppresses every fallback edge for that child. No partial mixing of approved and derived parents — once a space has *successfully* spoken (admin-of-both gate passed), its declarations are canonical. A child whose only declarations are unapproved or in-flight Mode B still gets URL-prefix fallback, so it isn't silently dropped.

The `npa:DerivedSubSpaceLink` tag carries `npa:derivationKind npa:byUrlPrefix` so consumers that want to exclude derived links can `FILTER NOT EXISTS { ?tag npa:childSpace ?child ; npa:parentSpace ?parent ; npa:derivationKind npa:byUrlPrefix }`. 

**Authority check (issue #296).** The link is derived only if the root definition of the child ref is signed with a key that the trust state approves for an admin of the parent ref. Anybody can publish a Space under any IRI, so the prefix alone links nothing: without the check a Space became a sub-space of any parent just by its IRI, the admins of the parent could not remove the link, and the queries behind sub-space lists do not look at the tag. An admin in common is not enough, because the publisher of the child chooses the admins that its root definition names. A Space that fails the check remains a Space in its own right, and an admin of each side can still declare the link. Three consequences:

- The pass depends on the admin rows, so it runs after the admin tier. It has no load-number filter, so an admin grant that arrives after the child takes effect in the cycle in which it arrives.
- When the signer stops being an admin of the parent, the derived link stays until the next full rebuild. The removal of an admin row is structural and flags that rebuild.
- The check is per ref pair, and the IRI-valued convenience triples are written for every pair that passes. If somebody publishes their own root definition for the parent IRI and a child under it, the edge between the two IRIs exists for consumers that are not ref-scoped. Closing this needs a decision on which ref an IRI stands for.

Fallback edges live **only in `npass:<…>`**, never in `npa:spacesGraph`. Each rebuild regenerates them; no separate cleanup path.

### Invalidation

Standard `npa:viaNanopub` DELETE on the originating declaration. The incremental-update admit query is re-run for affected `(child, parent)` pairs: in Mode B, removing one of two co-declarations causes the existence checks to fail and the link row to come down; in Mode A, removing the sole declaration drops the link directly.

Validated `npa:SubSpaceDeclaration` DELETEs in `npass:<…>` are **structural** — set `npa:needsFullRebuild` per [Operational details](#operational-details). Downstream consumers may have cached parent/child views, and once a child loses its only explicit declaration the URL-prefix fallback should re-engage on rebuild.

### Consumer pattern

Single SPARQL replaces Nanodash's `SpaceRepository.findSubspaces(...)` URL regex + map JOIN. The convenience direct triples cover both validated declarations and URL-prefix derivations, so the basic query shape is:

```sparql
PREFIX npa: <http://purl.org/nanopub/admin/>
SELECT DISTINCT ?subspace WHERE {
  GRAPH <http://purl.org/nanopub/admin/graph> {
    <http://purl.org/nanopub/admin/thisRepo> npa:hasCurrentSpaceState ?g .
  }
  GRAPH ?g { <PARENT_IRI> npa:hasSubSpace ?subspace . }
}
```

To exclude URL-prefix-derived edges, filter against the `npa:DerivedSubSpaceLink` tag:

```sparql
GRAPH ?g {
  <PARENT_IRI> npa:hasSubSpace ?subspace .
  FILTER NOT EXISTS {
    ?tag a npa:DerivedSubSpaceLink ;
         npa:parentSpace <PARENT_IRI> ;
         npa:childSpace ?subspace ;
         npa:derivationKind npa:byUrlPrefix .
  }
}
```

Querying the inverse direction (find all super-spaces of a given child) uses `<CHILD_IRI> npa:isSubSpaceOf ?superspace` with the same dedup / tag-filter shape.

## Maintained resources

A maintained resource is any resource (ontology, dataset, network, vocabulary, …) that a space declares responsibility for via `gen:isMaintainedBy` (resource → space direction). Multiple resources per space; a single resource may also name multiple maintaining spaces.

Distinct from sub-space relations: this is a resource→space link, not a space→space link. The resource doesn't need to be a space itself, isn't constrained by URL hierarchy, and carries no transitive role inheritance.

### Declaration paths

Predicate: `gen:isMaintainedBy` (in the `gen:` namespace alongside other space terms). Two paths produce the same `npa:MaintainedResourceDeclaration` extraction entry; downstream rules don't distinguish them:

1. **Embedded** in a `gen:Space` nanopub — `<resourceIri> gen:isMaintainedBy <thisSpaceIri>` triple in the assertion (object equals the Space being defined). One declaration per resource.
2. **Standalone** maintained-resource nanopub — `<resourceIri> gen:isMaintainedBy <spaceIri>` triple(s) in the assertion, gated by either of two equivalent nanopub-level type markers (extractor accepts both):
   - `npx:hasNanopubType gen:MaintainedResource` (resource-class marker; what Nanodash currently writes for resource-defining nanopubs that also assert `<r> rdf:type gen:MaintainedResource` in the assertion).
   - `npx:hasNanopubType gen:isMaintainedBy` or single-predicate-assertion auto-typing (predicate marker; for link-only nanopubs).

   Both shapes carry the same link triple. The assertion-level `<r> rdf:type gen:MaintainedResource` is informative only — the extractor doesn't gate on it; the `gen:isMaintainedBy` triple plus a nanopub-level type marker is sufficient. Multi-triple assertions are allowed (one nanopub may declare multiple resources for the same space).

### Extraction entry (in `npa:spacesGraph`)

```turtle
GRAPH npa:spacesGraph {
  npamrd:<artifactCode>_<resourceHash> a npa:MaintainedResourceDeclaration ;
                                       npa:resourceIri     <resourceIri> ;
                                       npa:maintainerSpace <spaceIri> ;
                                       npa:viaNanopub      <thisNP> ;
                                       npx:signedBy        <publishingAgent> ;
                                       npa:pubkeyHash      "<pubkeyHash>" ;
                                       dct:created         "<timestamp>"^^xsd:dateTime .
}
```

`<resourceHash> = Utils.createHash(<resourceIri>)` so a single nanopub declaring multiple resources mints distinct subjects without collision.

### Authority rule

A `(resource, space)` link enters `npass:<…>` iff the declaration's publisher is a validated **admin of the maintaining space** at materialization time. Single satisfaction mode — there is no Mode-B co-declaration shape because only one space is involved, so the two-sides-must-be-covered concern that drives sub-space Mode B doesn't apply. Maintainer-tier publishers do not qualify; admin authority is the single gate.

Admit-pass UPDATE (sketch, runs after the admin closure has settled in the per-tier loop). Validated declarations are copied into `npass:<…>` keeping their `npamrd:` subject:

```sparql
INSERT { GRAPH npass:<ts> {
  ?d a npa:MaintainedResourceDeclaration ;
     npa:resourceIri     ?r ;
     npa:maintainerSpace ?s ;
     npa:viaNanopub      ?d_np .
  ?r npa:isMaintainedBy        ?s .
  ?s npa:hasMaintainedResource ?r .
} }
WHERE {
  GRAPH npa:spacesGraph {
    ?d a npa:MaintainedResourceDeclaration ;
       npa:resourceIri     ?r ;
       npa:maintainerSpace ?s ;
       npa:pubkeyHash      ?pkh ;
       npa:viaNanopub      ?d_np .
  }
  FILTER NOT EXISTS { GRAPH npa:graph { ?_inv_d_np npx:invalidates ?d_np . } }
  GRAPH npass:<ts> {
    ?acct a npa:AccountState ; npa:agent ?publisher ; npa:pubkey ?pkh .
    # Mode A only: publisher is admin of the maintaining space.
    ?riA a gen:RoleInstantiation ; npa:inverseProperty gen:hasAdmin ;
         npa:forSpace ?s ; npa:forAgent ?publisher .
  }
  FILTER NOT EXISTS { GRAPH npass:<ts> {
    ?d a npa:MaintainedResourceDeclaration .
  } }
}
```

The admit pass also emits convenience triples directly on the resource and space IRIs (`<r> npa:isMaintainedBy <s>` and `<s> npa:hasMaintainedResource <r>`) so consumer queries don't need to traverse the declaration row.

No URL-prefix fallback. Resources don't generally sit under their maintaining space's URL hierarchy (e.g. `kpxl/gen/terms/…` maintained by `spaces/knowledgepixels`), so a prefix-based inference would yield mostly noise. Explicit `gen:isMaintainedBy` declarations are the only path.

No transitivity materialization. If a resource is maintained by space `Y` and `Y npa:isSubSpaceOf X`, the extractor does not also emit `<r> npa:isMaintainedBy <X>`. Consumers that want transitive containment compose property paths at query time:

```sparql
?r npa:isMaintainedBy/npa:isSubSpaceOf* ?s .
```

### Invalidation

Standard `npa:viaNanopub` DELETE on the originating declaration. The incremental-update admit query is re-run for affected `(resource, space)` pairs and the link row comes down with the source declaration.

Validated `npa:MaintainedResourceDeclaration` DELETEs in `npass:<…>` are **not structural** — they don't change the trust state or the role-tier closure, so the `npa:needsFullRebuild` flag is not set. Per-`viaNanopub` DELETE plus a re-run of the admit query suffices.

### Consumer pattern

```sparql
PREFIX npa: <http://purl.org/nanopub/admin/>
SELECT DISTINCT ?resource WHERE {
  GRAPH <http://purl.org/nanopub/admin/graph> {
    <http://purl.org/nanopub/admin/thisRepo> npa:hasCurrentSpaceState ?g .
  }
  GRAPH ?g { <SPACE_IRI> npa:hasMaintainedResource ?resource . }
}
```

The inverse direction (find the maintaining space(s) of a resource) uses `<RESOURCE_IRI> npa:isMaintainedBy ?space` with the same shape.

## Space aliases (`owl:sameAs`)

A space may declare `<canonical> owl:sameAs <alias>` in its `gen:Space` nanopub — typically when a space is renamed/re-created under a new IRI and earlier role/member nanopubs still point at the old (alias) IRI. Without alias handling, a `gen:hasRole` attachment or role instantiation whose `npa:forSpace` is the alias is keyed on an IRI that has no admin closure (the alias's own definition was superseded when the canonical one was created), so the attachment never validates and the role — with all its members — silently vanishes from the materialized state. See issue #113.

The design **honors** `owl:sameAs`: an admin of the canonical space governs roles/members attached to a declared alias. Role assignments and instantiations stay keyed on the IRI they were attached to (no row rewriting); authority flows canonical→alias via the admin-authority lookups.

### Extraction entry (in `npa:spacesGraph`)

For each `<spaceIri> owl:sameAs <aliasIri>` triple in a `gen:Space` nanopub whose subject is the Space IRI being defined (the embedded path; standalone `owl:sameAs` nanopubs are out of scope), emit one entry. Self-aliases (`<X> owl:sameAs <X>`) are rejected. Prefix `npaalias:` = `<http://purl.org/nanopub/admin/spacealias/>`:

```turtle
GRAPH npa:spacesGraph {
  npaalias:<artifactCode>_<aliasHash> a npa:SpaceAliasDeclaration ;
                       npa:canonicalSpace <spaceIRI> ;   # owl:sameAs subject — the space declaring the alias
                       npa:aliasSpace     <aliasIRI> ;   # owl:sameAs object — the absorbed alias
                       npa:viaNanopub     <thisNP> ;
                       npx:signedBy       <publishingAgent> ;
                       npa:pubkeyHash     "<pubkeyHash>" ;
                       dct:created        "<timestamp>"^^xsd:dateTime .
}
```

### Authority rule

The alias-admit pass runs after the admin closure has settled and before the attachment / role tiers. An alias edge is validated — emitting `<alias> npa:sameAsSpace <canonical>` into the space-state graph — iff **both** hold against the current admin closure:

1. **Authority** — the declaration's publisher (resolved via the mirrored trust-approved `AccountState`) is a validated admin of the **canonical** space. Same evidence rule as a `gen:hasRole` attachment; the alias is declared inside the canonical space's own `gen:Space` nanopub.
2. **Anti-hijack** — the alias must have **no admin who is not also an admin of the canonical space** (`admins(alias) ⊆ admins(canonical)`). The common rename case (`admins(alias) = ∅`, because the alias's definition was superseded) passes trivially; an attacker publishing `<evil> owl:sameAs <activeSpace>` is rejected because the active space has admins not in evil's set. This protects *active* spaces; it is intentionally permissive about fully-defunct alias IRIs (no current stakeholder to harm).

### Alias-aware authority lookups

Wherever a tier checks "publisher is an admin (or tier-role holder) of `?space`", the check also accepts authority over a canonical space that `?space` is an alias of:

```sparql
{ ?adminRI npa:forSpace ?space ; npa:inverseProperty gen:hasAdmin ; npa:forAgent ?publisher . }
UNION
{ ?space npa:sameAsSpace ?canon .
  ?adminRI npa:forSpace ?canon ; npa:inverseProperty gen:hasAdmin ; npa:forAgent ?publisher . }
```

This branch is added to the `gen:hasRole` attachment validation and to the admin / tiered-role publisher constraints of the maintainer/member/observer tiers. Single alias hop only (no transitive `sameAs` chains).

### Invalidation

Invalidating an alias declaration's nanopub is **structural** (flips `npa:needsFullRebuild`): the `npa:SpaceAliasDeclaration` row is DELETEd by subject, while the convenience `<alias> npa:sameAsSpace <canonical>` edge is left sticky and cleaned by the next periodic full rebuild — same staleness policy as sub-space declarations.

### Consumer pattern

Roles/members remain queryable under the alias IRI directly (they keep their `npa:forSpace`); the canonical view resolves the alias via the alt-ids Nanodash forwards from the space's `owl:sameAs`. The validated equivalence is also readable as `<alias> npa:sameAsSpace <canonical>` in the current space-state graph.

## Implementation phases

1. **Raw loading** — `TripleStore` init, loader writes full nanopubs of predefined types into `spaces` and emits add-only extraction triples into `npa:spacesGraph` with `npa:hasLoadNumber` stamps. Includes `npa:SubSpaceDeclaration` extraction (both embedded-in-`gen:Space` and standalone `gen:isSubSpaceOf` paths), `npa:MaintainedResourceDeclaration` extraction (both embedded-in-`gen:Space` and standalone `gen:isMaintainedBy` paths; see [Maintained resources](#maintained-resources)), `npa:SpaceAliasDeclaration` extraction (embedded `owl:sameAs` in `gen:Space` nanopubs; see [Space aliases](#space-aliases-owlsameas)), and `npa:hasIdPrefix` triples on `npa:SpaceRef` aggregates (see [Sub-space relations](#sub-space-relations)). Invalidations land in `npa:graph` as raw `npx:invalidates` triples (no separate extraction entry); see [Invalidations](#invalidations).
2. **Materialization** — new `AuthorityResolver` drives per-tier SPARQL UPDATE loops on load-number deltas for incremental updates; runs full rebuilds on trust-state flips and on the periodic `npa:needsFullRebuild` signal; manages the `npa:hasCurrentSpaceState` pointer and old-graph cleanup. Includes the explicit-declaration sub-space admit pass (Mode A + Mode B, copying validated `npa:SubSpaceDeclaration` rows into `npass:<…>`), the URL-prefix fallback admit pass (suppressed per child by any non-invalidated declaration), the maintained-resource admit pass (Mode A only, copying validated `npa:MaintainedResourceDeclaration` rows into `npass:<…>` plus convenience `<r> npa:isMaintainedBy <s>` / `<s> npa:hasMaintainedResource <r>` triples), the alias-admit pass (publisher-admin + anti-hijack gates, emitting `<alias> npa:sameAsSpace <canonical>` consumed by the alias-aware authority lookups; see [Space aliases](#space-aliases-owlsameas)), and the structural-rebuild flag on validated-declaration DELETE.
3. **Routes / metrics** — `/spaces` listing route (HTML + JSON), Prometheus gauges (rebuild duration, delta size, `processedUpTo` lag, distinct-subject totals).
4. **Nanodash migration** — publish with `gen:hasRootDefinition` and the predefined type IRIs; replace the 4-query chain with one query that resolves the current `npass:*` graph from the pointer (see [Querying the current space-state graph](#querying-the-current-space-state-graph)); drop `isAdminPubkey` gate and pinned templates/queries. Replace `SpaceRepository.findSubspaces(...)` URL regex with the single-query consumer pattern in [Sub-space relations](#sub-space-relations).

## Bootstrap

On first deployment, scan `meta` / `full` for the predefined types, load each matching nanopub whole into `spaces`, run one rebuild.

## Key files

| File | Role |
|------|------|
| `NanopubLoader.java` | Type-match + full-nanopub write + extraction into `npa:spacesGraph` + load-number stamping + trigger the materializer |
| `TripleStore.java` | `spaces` repo init |
| `MainVerticle.java` | `/spaces` listing route (HTML + JSON) |
| `MetricsCollector.java` | Rebuild duration, delta size, `processedUpTo` lag |
| **New:** `AuthorityResolver.java` | Mirror step, per-tier SPARQL UPDATE loops on load-number deltas, first-build on trust-state flips, pointer flip and old-graph drop |

## Querying the current space-state graph

Consumers (Nanodash, ad-hoc SPARQL users) resolve the live graph in-query by joining on the pointer in `npa:graph`:

```sparql
PREFIX npa: <http://purl.org/nanopub/admin/>
SELECT ... WHERE {
  GRAPH <http://purl.org/nanopub/admin/graph> {
    <http://purl.org/nanopub/admin/thisRepo> npa:hasCurrentSpaceState ?g .
  }
  GRAPH ?g {
    # actual space-state pattern here
  }
}
```

This is the *only* recommended pattern. Do **not** resolve the pointer in a separate request and then issue a second query against a frozen `npass:<hash>_<n>` IRI: a trust-state flip between the two requests will leave the second query reading an orphaned graph that is about to be dropped (or already gone). Resolving the pointer in the same SPARQL transaction as the actual read is atomic across flips.

Two consequences of using this pattern:

- A consumer never needs to know the trust-state hash or load counter — those are internal to the materializer.
- There is no `for-space` HTTP redirect: it would have to resolve the pointer at request time and return a frozen graph IRI, reintroducing the same race the in-query pattern is designed to avoid.

### What the state graph does and does not carry per RoleInstantiation

Every validated `gen:RoleInstantiation` in the state graph carries:

- `npa:forSpace` — the Space IRI
- `npa:forAgent` — the agent IRI
- `npa:viaNanopub` — the source nanopub
- `npa:inverseProperty gen:hasAdmin` — *only* on admin-tier RIs (pinned)

Non-admin RIs intentionally do not carry their role predicate or tier class in the state graph: those are dropped after validation, since the same RI subject can validate against multiple tier rules and only one row is written per nanopub.

To recover the role predicate per-RI, join back to `npa:spacesGraph` on the same `?ri` IRI (the `npari:<artifactCode>` is shared across both graphs):

```sparql
GRAPH ?g { ?ri a gen:RoleInstantiation ; npa:forAgent ?agent . }    # state graph
GRAPH npa:spacesGraph {
  { ?ri npa:regularProperty ?pred } UNION { ?ri npa:inverseProperty ?pred }
}
```

### Worked example — agents in a space, with names and approval status

The materializer only writes *validated* RIs into the state graph. Some space-relevant nanopubs are extracted but never validate — typically because the publisher (or, for `PUBLISHER_IS_SELF`, the agent) has no `npa:AccountState` in the trust state. Consumers that want to surface those rows alongside the validated set (e.g. for a "people who self-declared but aren't approved yet" UI section) read the **universe** from `npa:spacesGraph` and tag rows by checking against the state graph.

The recommended one-query pattern combines:

1. Universe enumeration from the extraction graph (drives row generation).
2. `EXISTS` checks against the state graph for `(space, agent)` validation and against the mirrored `AccountState` rows for trust visibility — `EXISTS` is critical here so per-agent flags don't multiply rows.
3. A three-way status: `approved` / `tier-mismatch` / `agent-unknown`.
4. `OPTIONAL { GRAPH ?g { ?agent foaf:name ?name } }` against the spaces state graph — the canonical name is mirrored in alongside `AccountState` rows, so no cross-repo join is needed for the `approved` and `tier-mismatch` rows.

```sparql
PREFIX npa:  <http://purl.org/nanopub/admin/>
PREFIX gen:  <https://w3id.org/kpxl/gen/terms/>
PREFIX foaf: <http://xmlns.com/foaf/0.1/>

SELECT ?agent ?name ?status
       (GROUP_CONCAT(DISTINCT ?role; separator=", ") AS ?roles)
WHERE {
  GRAPH <http://purl.org/nanopub/admin/graph> {
    <http://purl.org/nanopub/admin/thisRepo> npa:hasCurrentSpaceState ?g .
  }

  # Universe: every extracted RoleInstantiation for the space, validated or not.
  GRAPH npa:spacesGraph {
    ?ri a gen:RoleInstantiation ;
        npa:forSpace <SPACE_IRI> ;
        npa:forAgent ?agent .
    OPTIONAL {
      { ?ri npa:regularProperty ?pred } UNION { ?ri npa:inverseProperty ?pred }
    }
  }
  BIND(IF(BOUND(?pred), STR(?pred), "?") AS ?role)

  # Per-agent flags via EXISTS so they don't multiply rows.
  BIND(EXISTS {
    GRAPH ?g {
      ?riV a gen:RoleInstantiation ;
           npa:forSpace <SPACE_IRI> ;
           npa:forAgent ?agent .
    }
  } AS ?hasValidatedRI)
  BIND(EXISTS {
    GRAPH ?g { ?acct a npa:AccountState ; npa:agent ?agent . }
  } AS ?hasAccountState)

  BIND(IF(?hasValidatedRI, "approved",
       IF(?hasAccountState, "tier-mismatch", "agent-unknown")) AS ?status)

  OPTIONAL { GRAPH ?g { ?agent foaf:name ?name } }
}
GROUP BY ?agent ?name ?status
ORDER BY ?status ?agent
```

Three-way status semantics:

| status | meaning |
|---|---|
| `approved` | At least one of the agent's RIs in this space passed tier validation; the agent is a recognised member at some tier. |
| `tier-mismatch` | The agent has an `AccountState` in the trust state (so they're a known account) but no RI for this space validated at any tier. Typical cause: a role was granted to them but the granting publisher's tier didn't qualify under the role's declared `hasRoleType`. |
| `agent-unknown` | The agent has no `AccountState` at all — they're outside the trust state's reach. Self-declarations from such agents extract correctly but never validate. |

Common UI filters as one-line additions before `GROUP BY`:

| filter | clause |
|---|---|
| Validated only | `FILTER(?status = "approved")` |
| Hide outside-the-trust-radius agents | `FILTER(?status != "agent-unknown")` |
| Unapproved only | `FILTER(?status != "approved")` |

### Operational notes for the query above

- **Names are mirrored into the spaces state graph alongside `AccountState` rows** — one canonical `foaf:name` per agent, picked at trust-state-flip time (per-(agent, pubkey) latest by `dct:created`; per-agent MAX(ratio), MIN(name) lex tiebreak). Read directly from `?g`; no cross-repo `SERVICE` is needed.
- **`agent-unknown` agents have no mirrored name** — the mirror only covers agents with an `AccountState`. Self-declared agents outside the trust radius will appear in the result with `?name` unbound. If a UI needs to show those names too, add a `SERVICE <http://query:9393/repo/full> { OPTIONAL { ?agent foaf:name ?name } }` block guarded by `FILTER(?status = "agent-unknown")` (use the docker-compose service name, not `localhost`, since `SERVICE` resolves inside the RDF4J container).

## Verification

- Unit: closures, incremental delta correctness (same result as a full rebuild), invalidation cleanup (sticky, non-cascading), rebuild idempotence. Sub-space-specific: `npa:hasIdPrefix` enumeration matches the IRI normalisation (no trailing slash, no host-only-with-extra-segment edge cases).
- Integration: space definition, admin chain depth ≥ 2, role definition + attachment + instantiation, supersession, trust-state flip (full rebuild + pointer flip + old-graph drop), root retraction. Sub-space-specific: Mode-A admit (single dual-admin publisher); Mode-B admit (two single-side admin publishers, both orderings tested); URL-prefix fallback appears for declaration-less child and is suppressed once any non-invalidated declaration on that child exists; invalidating one of two co-declarations drops the link; invalidating the sole Mode-A declaration drops the link and re-engages the URL-prefix fallback on rebuild.
- End-to-end: Space page renders from `spaces` alone; steady-state reads do not `SERVICE`-join to `trust` (the mirror step runs at trust-state-flip time via Java-level cross-repo copy, not at read time). Nanodash sub-space panel renders entirely from one query against `npass:<…>` instead of the URL-regex map.

### Replay on live records

`ResolverReplayExperimentTest` runs the resolver on an export of the space records of a live instance, in the in-memory test store. It is skipped in a normal test run and needs a data directory:

```
scripts/export-spaces-replay-input.sh /tmp/replay
./mvnw test -Dtest=ResolverReplayExperimentTest -Dspaces.experiment.data=/tmp/replay -Dspaces.experiment.runs=5
./mvnw test -Dtest=ResolverReplayExperimentTest -Dspaces.experiment.data=/tmp/replay -Dspaces.experiment.part=inject
```

The first call loads the records in the instance's own order and in random orders, in 20 batches with one incremental cycle each, and compares the result with a full build over the same records. The second adds generated records to the real ones: grants, revocations, attachments, definitions and retractions by an agent without a role or with too low a role, which must change nothing in an existing space, and authorized ones, whose effect it reports. The class comment lists the options (`batches=1` tests the full build alone, `subset=additions` leaves out everything that removes something) and what is asserted. Reports go to `<data-dir>/results`: one line per order in `runs-*.csv`, every differing row in `differences-*.tsv`, and one `inject-<class>.txt` per kind of generated record.

On about 5,000 space nanopubs a full build takes about a minute and an order with 20 cycles five to ten minutes on one core, so a long series is best split over several JVMs through the class's `main` method, one range of seeds each (`-Dspaces.experiment.seedFrom`).

Two differences between incremental cycles and a full build are expected and reported without failing the test: before a flagged rebuild, rows whose basis was retracted are still there; and without any flag, the graphs can differ in which grant record backs an admin who has several, and in the `DerivedSubSpaceLink` tag on a sub-space link whose declaration arrived later.
