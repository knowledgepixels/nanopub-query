package com.knowledgepixels.query;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Date;

import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Literal;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
import org.eclipse.rdf4j.model.vocabulary.DCTERMS;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.query.QueryLanguage;
import org.eclipse.rdf4j.repository.Repository;
import org.eclipse.rdf4j.repository.RepositoryConnection;
import org.eclipse.rdf4j.repository.sail.SailRepository;
import org.eclipse.rdf4j.sail.memory.MemoryStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nanopub.vocabulary.NPA;

import com.knowledgepixels.query.vocabulary.GEN;
import com.knowledgepixels.query.vocabulary.SpacesVocab;

/**
 * End-to-end execution tests for role revocation / detachment (issue #129), run against an
 * in-memory store the same way {@link AuthorityResolverTierIsolationTest} exercises the
 * downstream tiers. Validates the runtime SPARQL behaviour the string-contract tests in
 * {@link AuthorityResolverRevocationTest} can't: the authorization-scoped latest-wins, the
 * per-tier authority matrix, the root-admin exemption, and the displacement deletes.
 */
class AuthorityResolverRevocationBehaviorTest {

    private static final ValueFactory vf = SimpleValueFactory.getInstance();
    private static final IRI STATE = SpacesVocab.forSpaceState(
            "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789", 1L);
    private static final IRI SPACES = SpacesVocab.SPACES_GRAPH;
    private static final IRI ADMINGRAPH = NPA.GRAPH;

    private static IRI npa(String ln) { return vf.createIRI(NPA.NAMESPACE, ln); }
    private static IRI ex(String ln)  { return vf.createIRI("http://example.org/", ln); }

    private static final IRI S      = ex("space-S");
    private static final IRI R1     = ex("ref-R1");
    private static final IRI ALICE  = ex("alice");     // admin of R1
    private static final IRI DAVE   = ex("dave");      // root admin of R1
    private static final Literal PKH_A = vf.createLiteral("pkhA");   // Alice
    private static final Literal PKH_D = vf.createLiteral("pkhD");   // Dave (root)

    private static final IRI ROLE_X = ex("roleX");
    private static final IRI PRED   = ex("hasMember");
    private static final Date OLD = new Date(1_000_000L);
    private static final Date NEW = new Date(2_000_000L);

    private Repository repo;
    private RepositoryConnection c;

    @BeforeEach
    void setUp() {
        repo = new SailRepository(new MemoryStore());
        repo.init();
        c = repo.getConnection();
        refIri(R1, S);
        account("acctA", ALICE, PKH_A);
        account("acctD", DAVE, PKH_D);
        admin("adm_a", R1, S, ALICE);
        // Dave is a root admin (constitutional) AND materialized as an admin RI.
        admin("adm_d", R1, S, DAVE);
        c.add(ex("def_R1"), RDF.TYPE, SpacesVocab.SPACE_DEFINITION, SPACES);
        c.add(ex("def_R1"), SpacesVocab.FOR_SPACE_REF, R1, SPACES);
        c.add(ex("def_R1"), SpacesVocab.HAS_ROOT_ADMIN, DAVE, SPACES);
        c.add(ex("def_R1"), SpacesVocab.PUBKEY_HASH, PKH_D, SPACES);   // Dave signs it
        c.add(R1, SpacesVocab.ROOT_NANOPUB, ex("np_def"), SPACES);     // def_R1 is the root definition
        c.add(ex("def_R1"), SpacesVocab.VIA_NANOPUB, ex("np_def"), SPACES);
    }

    @AfterEach
    void tearDown() {
        if (c != null) c.close();
        if (repo != null) repo.shutDown();
    }

    // ---------------- non-admin instantiation revocation: inline suppression ----------------

    @Test
    void memberRevocation_newerThanGrant_isSuppressed() {
        seedMemberGrant(ex("mallory"), OLD);
        revocation("rev1", ex("mallory"), ROLE_X, PKH_A, NEW);   // admin-authored, newer
        runMemberTier();
        assertFalse(memberInRef(ex("mallory")),
                "a newer admin-authored revocation suppresses the member grant");
    }

    @Test
    void memberReassignment_newerThanRevocation_wins() {
        seedMemberGrant(ex("mallory"), NEW);                     // grant is the newer assertion
        revocation("rev1", ex("mallory"), ROLE_X, PKH_A, OLD);   // older revocation loses
        runMemberTier();
        assertTrue(memberInRef(ex("mallory")),
                "a re-assignment newer than the revocation re-grants the role");
    }

    @Test
    void memberRevocation_byUnauthorizedKey_isIgnored() {
        seedMemberGrant(ex("mallory"), OLD);
        account("acctNobody", ex("nobody"), vf.createLiteral("pkhN"));   // holds no role
        revocation("rev1", ex("mallory"), ROLE_X, vf.createLiteral("pkhN"), NEW);
        runMemberTier();
        assertTrue(memberInRef(ex("mallory")),
                "a revocation from a key with no qualifying tier does not suppress");
    }

    @Test
    void memberRevocation_byMaintainer_isAuthorized() {
        seedMemberGrant(ex("mallory"), OLD);
        // A maintainer of R1 (not admin) authors the revocation — allowed for the member tier.
        account("acctMaint", ex("mona"), vf.createLiteral("pkhM"));
        tierRI("mri", R1, ex("mona"), GEN.MAINTAINER_ROLE);
        revocation("rev1", ex("mallory"), ROLE_X, vf.createLiteral("pkhM"), NEW);
        runMemberTier();
        assertFalse(memberInRef(ex("mallory")),
                "a maintainer may revoke a member (matrix), even via the admin-pub arm");
    }

    @Test
    void observerSelfLeave_isAuthorized() {
        // Observer grant for mallory, then mallory revokes their own role (self-leave).
        seedObserverGrant(ex("mallory"), OLD);
        account("acctMallory", ex("mallory"), vf.createLiteral("pkhMal"));
        revocation("rev1", ex("mallory"), ROLE_X, vf.createLiteral("pkhMal"), NEW);
        runToFixpoint(AuthorityResolver.nonAdminTierUpdate(
                STATE, -1, GEN.OBSERVER_ROLE, AuthorityResolver.PUBLISHER_IS_ADMIN));
        assertFalse(memberInRef(ex("mallory")), "an agent may always leave its own role");
    }

    // ---------------- downward grants by non-admin tiers ----------------

    @Test
    void memberGrant_byMaintainer_isRecognized() {
        // A maintainer of R1 (not admin) grants the member role: the member(maint-pub) pass.
        attachRoleX(GEN.MEMBER_ROLE);
        account("acctMaint", ex("mona"), vf.createLiteral("pkhM"));
        tierRI("mri", R1, ex("mona"), GEN.MAINTAINER_ROLE);
        extInstantiation("ri_m", S, ex("mallory"), PRED, vf.createLiteral("pkhM"), ex("np_m"), OLD);
        runToFixpoint(AuthorityResolver.nonAdminTierUpdate(STATE, -1, GEN.MEMBER_ROLE,
                AuthorityResolver.publisherIsTieredRole(GEN.MAINTAINER_ROLE)));
        assertTrue(memberInRef(ex("mallory")), "a maintainer's member grant is validated");
    }

    @Test
    void memberGrant_byObserver_isNotRecognized() {
        // Same grant, but the signer only holds an observer-tier role in R1.
        attachRoleX(GEN.MEMBER_ROLE);
        account("acctObs", ex("olaf"), vf.createLiteral("pkhO"));
        tierRI("ori", R1, ex("olaf"), GEN.OBSERVER_ROLE);
        extInstantiation("ri_m", S, ex("mallory"), PRED, vf.createLiteral("pkhO"), ex("np_m"), OLD);
        runToFixpoint(AuthorityResolver.nonAdminTierUpdate(STATE, -1, GEN.MEMBER_ROLE,
                AuthorityResolver.publisherIsTieredRole(GEN.MAINTAINER_ROLE)));
        assertFalse(memberInRef(ex("mallory")),
                "the signer's tier is read from its own row, not from a shared predicate");
    }

    @Test
    void observerGrant_byMember_isRecognized() {
        attachRoleX(GEN.OBSERVER_ROLE);
        account("acctMem", ex("mia"), vf.createLiteral("pkhMe"));
        tierRI("meri", R1, ex("mia"), GEN.MEMBER_ROLE);
        extInstantiation("ri_o", S, ex("mallory"), PRED, vf.createLiteral("pkhMe"), ex("np_o"), OLD);
        runToFixpoint(AuthorityResolver.nonAdminTierUpdate(STATE, -1, GEN.OBSERVER_ROLE,
                AuthorityResolver.publisherIsTieredRole(GEN.MEMBER_ROLE)));
        assertTrue(memberInRef(ex("mallory")), "a member's observer grant is validated");
    }

    // ---------------- one grant, several matching roles ----------------

    private static final IRI ROLE_M = ex("roleM");   // maintainer tier, predicate PRED
    private static final IRI ROLE_O = ex("roleO");   // observer tier, same predicate PRED

    private void attachAndDeclare(String n, IRI role, IRI tier) {
        extAttachment("att_" + n, S, role, PKH_A, ex("np_att_" + n), OLD);
        runToFixpoint(AuthorityResolver.attachmentValidationUpdate(STATE, -1));
        roleDecl("rd_" + n, role, tier, GEN.HAS_INVERSE_PROPERTY, PRED, ex("np_rd_" + n));
    }

    private void runAdminPub(IRI tier) {
        runToFixpoint(AuthorityResolver.nonAdminTierUpdate(STATE, -1, tier, AuthorityResolver.PUBLISHER_IS_ADMIN));
    }

    private boolean holds(IRI agent, IRI role, IRI tier) {
        return ask("?ri a gen:RoleInstantiation ; npa:forSpaceRef <" + R1 + "> ; npa:forAgent <" + agent + "> ;"
                + " gen:hasRole <" + role + "> ; npa:hasRoleType <" + tier + "> .");
    }

    @Test
    void oneGrant_twoRolesSharingAPredicate_fromScratch_yieldsBoth() {
        // Both roles are attached before the tiers run (full-build order: maintainer, observer).
        attachAndDeclare("m", ROLE_M, GEN.MAINTAINER_ROLE);
        attachAndDeclare("o", ROLE_O, GEN.OBSERVER_ROLE);
        extInstantiation("ri_x", S, ex("mallory"), PRED, PKH_A, ex("np_x"), OLD);
        runAdminPub(GEN.MAINTAINER_ROLE);
        runAdminPub(GEN.OBSERVER_ROLE);
        assertTrue(holds(ex("mallory"), ROLE_M, GEN.MAINTAINER_ROLE), "maintainer role");
        assertTrue(holds(ex("mallory"), ROLE_O, GEN.OBSERVER_ROLE), "observer role");
    }

    @Test
    void oneGrant_twoRolesSharingAPredicate_observerAttachedFirst_yieldsBoth() {
        // Incremental order: the observer role is attached and materialized first; the
        // maintainer role is attached later. The result must equal the from-scratch one.
        attachAndDeclare("o", ROLE_O, GEN.OBSERVER_ROLE);
        extInstantiation("ri_x", S, ex("mallory"), PRED, PKH_A, ex("np_x"), OLD);
        runAdminPub(GEN.OBSERVER_ROLE);
        attachAndDeclare("m", ROLE_M, GEN.MAINTAINER_ROLE);
        runAdminPub(GEN.MAINTAINER_ROLE);
        assertTrue(holds(ex("mallory"), ROLE_O, GEN.OBSERVER_ROLE), "observer role");
        assertTrue(holds(ex("mallory"), ROLE_M, GEN.MAINTAINER_ROLE),
                "the maintainer role is not hidden by the earlier observer row");
    }

    @Test
    void roleGrantedInTheSameNanopubAsAnAdminGrant_isRecognized() {
        // One nanopub makes Mallory an admin and gives her ROLE_X. The admin row (same ref,
        // agent and nanopub) must not hide the member role.
        attachRoleX(GEN.MEMBER_ROLE);
        admin("adm_mal", R1, S, ex("mallory"));
        c.add(ex("adm_mal"), SpacesVocab.VIA_NANOPUB, ex("np_both"), STATE);
        extInstantiation("ri_m", S, ex("mallory"), PRED, PKH_A, ex("np_both"), OLD);
        runMemberTier();
        assertTrue(holds(ex("mallory"), ROLE_X, GEN.MEMBER_ROLE), "member role alongside the admin row");
    }

    // ---------------- gen:hasAdmin is reserved for the admin tier ----------------

    @Test
    void customRoleWithAdminPredicate_doesNotMaterialize() {
        // An admin attaches an observer-tier role whose declared predicate is gen:hasAdmin.
        // Mallory then self-attests it. Without the guard the observer(self) pass would write
        // a row with npa:inverseProperty gen:hasAdmin, which every admin lookup reads as an
        // admin row.
        extAttachment("att1", S, ROLE_X, PKH_A, ex("np_att"), OLD);
        runToFixpoint(AuthorityResolver.attachmentValidationUpdate(STATE, -1));
        roleDecl("rd1", ROLE_X, GEN.OBSERVER_ROLE, GEN.HAS_INVERSE_PROPERTY, GEN.HAS_ADMIN, ex("np_rd"));
        account("acctMal", ex("mallory"), vf.createLiteral("pkhMal"));
        extInstantiation("ri_x", S, ex("mallory"), GEN.HAS_ADMIN, vf.createLiteral("pkhMal"), ex("np_x"), OLD);
        runToFixpoint(AuthorityResolver.nonAdminTierUpdate(STATE, -1, GEN.OBSERVER_ROLE,
                AuthorityResolver.PUBLISHER_IS_SELF));
        assertFalse(adminInRef(ex("mallory")), "no admin-shaped row from a non-admin tier");
        assertFalse(ask("?ri a gen:RoleInstantiation ; npa:forAgent <" + ex("mallory") + "> ."),
                "the role is not materialized at all");
    }

    // ---------------- non-admin instantiation revocation: displacement delete ----------------

    @Test
    void memberRevocation_displacesAlreadyMaterializedRow() {
        seedMemberGrant(ex("mallory"), OLD);
        runMemberTier();
        assertTrue(memberInRef(ex("mallory")), "precondition: member materialized");
        // Revocation arrives in a later cycle; the displacement DELETE removes the row.
        revocation("rev1", ex("mallory"), ROLE_X, PKH_A, NEW);
        executeUpdate(AuthorityResolver.roleRevocationDelete(STATE, -1, GEN.MEMBER_ROLE));
        assertFalse(memberInRef(ex("mallory")),
                "displacement delete removes an already-materialized revoked member");
    }

    // ---------------- detachment ----------------

    @Test
    void roleDetachment_displacesAttachment() {
        extAttachment("att1", S, ROLE_X, PKH_A, ex("np_att"), OLD);
        runToFixpoint(AuthorityResolver.attachmentValidationUpdate(STATE, -1));
        assertTrue(hasAssignment(R1, ROLE_X), "precondition: attachment materialized");
        detachment("det1", ROLE_X, PKH_A, NEW);                  // admin-authored, newer
        executeUpdate(AuthorityResolver.roleDetachmentDelete(STATE, -1));
        assertFalse(hasAssignment(R1, ROLE_X),
                "a newer admin-authored detachment removes the attachment");
    }

    // ---------------- admin revocation + root-admin exemption ----------------

    // Only a root admin, or the admin itself, can revoke an admin role. The seeded admin RIs
    // are given a viaNanopub + extraction-side dct:created so the delete's candidate-timestamp
    // join resolves.

    @Test
    void adminRevocation_byRootAdmin_removesPlainAdmin() {
        attachAdminSource(ex("adm_a"), "anp_a", OLD);   // Alice's seeded admin RI
        adminRevocation("revA", ALICE, PKH_D, NEW);     // Dave (root) revokes Alice
        executeUpdate(AuthorityResolver.adminRevocationDelete(STATE, -1));

        assertFalse(adminInRef(ALICE), "a plain admin is removed by a root admin's revocation");
        assertTrue(adminInRef(DAVE), "the root admin is untouched");
    }

    @Test
    void adminRevocation_byPeerAdmin_isInert_andRootAdminIsExempt() {
        // Carol (a plain admin) revokes both Alice (plain admin) and Dave (root admin).
        // Neither takes effect: a non-root admin cannot revoke another admin, and a root
        // admin cannot be revoked by anyone.
        IRI carol = ex("carol");
        Literal pkhC = vf.createLiteral("pkhC");
        account("acctC", carol, pkhC);
        admin("adm_c", R1, S, carol);
        attachAdminSource(ex("adm_a"), "anp_a", OLD);
        attachAdminSource(ex("adm_d"), "anp_d", OLD);
        adminRevocation("revA", ALICE, pkhC, NEW);      // Carol revokes Alice
        adminRevocation("revD", DAVE, pkhC, NEW);       // Carol revokes Dave (root)
        executeUpdate(AuthorityResolver.adminRevocationDelete(STATE, -1));

        assertTrue(adminInRef(ALICE), "a peer admin's revocation of a plain admin is inert");
        assertTrue(adminInRef(DAVE), "a root admin is constitutional — revocation is inert");
    }

    @Test
    void adminRevocation_mutualBetweenPlainAdmins_leavesBothInPlace() {
        // Alice and Carol revoke each other. Under peer revocation this had two consistent
        // outcomes (either one stays), so the result depended on evaluation order. With
        // root-or-self authority both revocations are inert and the outcome is unique.
        IRI carol = ex("carol");
        Literal pkhC = vf.createLiteral("pkhC");
        account("acctC", carol, pkhC);
        admin("adm_c", R1, S, carol);
        attachAdminSource(ex("adm_a"), "anp_a", OLD);
        attachAdminSource(ex("adm_c"), "anp_c", OLD);
        adminRevocation("revA", ALICE, pkhC, NEW);      // Carol revokes Alice
        adminRevocation("revC", carol, PKH_A, NEW);     // Alice revokes Carol
        executeUpdate(AuthorityResolver.adminRevocationDelete(STATE, -1));

        assertTrue(adminInRef(ALICE), "Alice stays");
        assertTrue(adminInRef(carol), "Carol stays");
    }

    @Test
    void adminRevocation_selfLeave_removesPlainAdmin_butNotRootAdmin() {
        attachAdminSource(ex("adm_a"), "anp_a", OLD);
        attachAdminSource(ex("adm_d"), "anp_d", OLD);
        adminRevocation("revA", ALICE, PKH_A, NEW);     // Alice leaves
        adminRevocation("revD", DAVE, PKH_D, NEW);      // Dave (root) tries to leave
        executeUpdate(AuthorityResolver.adminRevocationDelete(STATE, -1));

        assertFalse(adminInRef(ALICE), "a plain admin may leave");
        assertTrue(adminInRef(DAVE), "a root admin cannot leave (decision D2)");
    }

    @Test
    void adminTier_fromScratch_appliesRootAdminRevocationWithoutMaterializedRevoker() {
        // Full-build shape: no admin row is materialized yet. Dave (root) granted Alice the
        // admin role and later revoked it. Because root-admin authority is read from the root
        // definition, not from materialized admin rows, the revocation already suppresses
        // Alice in the pass that would otherwise admit her.
        c.remove(ex("adm_a"), null, null, STATE);
        c.remove(ex("adm_d"), null, null, STATE);
        c.add(ex("def_R1"), SpacesVocab.VIA_NANOPUB, ex("np_def"), SPACES);   // ref is alive
        extAdminGrant("grantD", DAVE, PKH_D, OLD);      // Dave affirms himself
        extAdminGrant("grantA", ALICE, PKH_D, OLD);     // Dave grants Alice
        adminRevocation("revA", ALICE, PKH_D, NEW);     // Dave revokes Alice
        runToFixpoint(AuthorityResolver.adminTierUpdate(STATE, -1));

        assertTrue(adminInRef(DAVE), "the root admin materializes");
        assertFalse(adminInRef(ALICE), "the revoked grant is never admitted");
    }

    @Test
    void adminTier_fromScratch_peerRevocationDoesNotSuppress() {
        // Same shape, but the revocation of Alice comes from Carol, a plain admin whom Dave
        // also granted. It is inert, so all three are admitted whatever the order.
        IRI carol = ex("carol");
        Literal pkhC = vf.createLiteral("pkhC");
        account("acctC", carol, pkhC);
        c.remove(ex("adm_a"), null, null, STATE);
        c.remove(ex("adm_d"), null, null, STATE);
        c.add(ex("def_R1"), SpacesVocab.VIA_NANOPUB, ex("np_def"), SPACES);
        extAdminGrant("grantD", DAVE, PKH_D, OLD);
        extAdminGrant("grantA", ALICE, PKH_D, OLD);
        extAdminGrant("grantC", carol, PKH_D, OLD);
        adminRevocation("revA", ALICE, pkhC, NEW);      // Carol revokes Alice
        runToFixpoint(AuthorityResolver.adminTierUpdate(STATE, -1));

        assertTrue(adminInRef(DAVE), "root admin");
        assertTrue(adminInRef(carol), "Carol is admitted");
        assertTrue(adminInRef(ALICE), "Alice is admitted: a peer admin's revocation is inert");
    }

    // ---------------- read-path canary (published consumer queries) ----------------

    @Test
    void canary_getSpaceMembers_validatedFlagFlipsFalseOnRevocation() {
        // The published get-space-members query (knowledgepixels/nanodash, GET_SPACE_MEMBERS)
        // computes ?validated via EXISTS over the CURRENT space-state graph:
        //   graph ?g { ?vri a gen:RoleInstantiation ; npa:forSpaceRef ?ref ;
        //                    npa:forAgent ?member ; npa:viaNanopub ?np }
        // A revoked member must flip ?validated true -> false (the member still lists from the
        // raw spacesGraph, but is flagged unvalidated). No query change is needed.
        seedMemberGrant(ex("mallory"), OLD);
        runMemberTier();
        assertTrue(memberValidated(ex("mallory"), ex("np_m")),
                "precondition: member is validated in the state graph");
        revocation("rev1", ex("mallory"), ROLE_X, PKH_A, NEW);
        executeUpdate(AuthorityResolver.roleRevocationDelete(STATE, -1, GEN.MEMBER_ROLE));
        assertFalse(memberValidated(ex("mallory"), ex("np_m")),
                "get-space-members ?validated flips to false for a revoked member");
    }

    @Test
    void canary_getSpaceRoles_roleDisappearsOnDetachment() {
        // The published get-space-roles query reads gen:RoleAssignment rows from the current
        // space-state graph (npa:forSpaceRef ?ref ; gen:hasRole ?role). A detached role must
        // disappear from that listing. No query change is needed.
        extAttachment("att1", S, ROLE_X, PKH_A, ex("np_att"), OLD);
        runToFixpoint(AuthorityResolver.attachmentValidationUpdate(STATE, -1));
        assertTrue(hasAssignment(R1, ROLE_X), "precondition: role listed for the ref");
        detachment("det1", ROLE_X, PKH_A, NEW);
        executeUpdate(AuthorityResolver.roleDetachmentDelete(STATE, -1));
        assertFalse(hasAssignment(R1, ROLE_X),
                "get-space-roles no longer lists a detached role");
    }

    // ---------------- seeding helpers ----------------

    private void refIri(IRI ref, IRI iri) { c.add(ref, SpacesVocab.SPACE_IRI, iri, SPACES); }

    private void account(String name, IRI agent, Literal pkh) {
        IRI a = ex(name);
        c.add(a, RDF.TYPE, npa("AccountState"), STATE);
        c.add(a, npa("agent"), agent, STATE);
        c.add(a, npa("pubkey"), pkh, STATE);
    }

    private void admin(String name, IRI ref, IRI iri, IRI agent) {
        IRI ri = ex(name);
        c.add(ri, RDF.TYPE, GEN.ROLE_INSTANTIATION, STATE);
        c.add(ri, SpacesVocab.FOR_SPACE_REF, ref, STATE);
        c.add(ri, SpacesVocab.FOR_SPACE, iri, STATE);
        c.add(ri, SpacesVocab.INVERSE_PROPERTY, GEN.HAS_ADMIN, STATE);
        c.add(ri, SpacesVocab.FOR_AGENT, agent, STATE);
    }

    /** A materialized non-admin RI carrying npa:hasRoleType (used to qualify a revoker). */
    private void tierRI(String name, IRI ref, IRI agent, IRI tier) {
        IRI ri = ex(name);
        c.add(ri, RDF.TYPE, GEN.ROLE_INSTANTIATION, STATE);
        c.add(ri, SpacesVocab.FOR_SPACE_REF, ref, STATE);
        c.add(ri, SpacesVocab.FOR_AGENT, agent, STATE);
        c.add(ri, SpacesVocab.HAS_ROLE_TYPE, tier, STATE);
    }

    private void loadNum(IRI np) { c.add(np, npa("hasLoadNumber"), vf.createLiteral(0L), ADMINGRAPH); }

    private void extAttachment(String name, IRI iri, IRI role, Literal pkh, IRI np, Date created) {
        IRI ra = ex(name);
        c.add(ra, RDF.TYPE, GEN.ROLE_ASSIGNMENT, SPACES);
        c.add(ra, SpacesVocab.FOR_SPACE, iri, SPACES);
        c.add(ra, GEN.HAS_ROLE, role, SPACES);
        c.add(ra, SpacesVocab.PUBKEY_HASH, pkh, SPACES);
        c.add(ra, SpacesVocab.VIA_NANOPUB, np, SPACES);
        c.add(ra, DCTERMS.CREATED, vf.createLiteral(created), SPACES);
        loadNum(np);
    }

    private void roleDecl(String name, IRI role, IRI tier, IRI dirDeclProp, IRI pred, IRI np) {
        IRI rd = ex(name);
        c.add(rd, RDF.TYPE, SpacesVocab.ROLE_DECLARATION, SPACES);
        c.add(rd, SpacesVocab.HAS_ROLE_TYPE, tier, SPACES);
        c.add(rd, SpacesVocab.ROLE, role, SPACES);
        c.add(rd, dirDeclProp, pred, SPACES);
        c.add(rd, SpacesVocab.VIA_NANOPUB, np, SPACES);
        loadNum(np);
    }

    private void extInstantiation(String name, IRI iri, IRI agent, IRI pred, Literal pkh, IRI np, Date created) {
        IRI ri = ex(name);
        c.add(ri, RDF.TYPE, GEN.ROLE_INSTANTIATION, SPACES);
        c.add(ri, SpacesVocab.FOR_SPACE, iri, SPACES);
        c.add(ri, SpacesVocab.FOR_AGENT, agent, SPACES);
        c.add(ri, SpacesVocab.INVERSE_PROPERTY, pred, SPACES);
        c.add(ri, SpacesVocab.PUBKEY_HASH, pkh, SPACES);
        c.add(ri, SpacesVocab.VIA_NANOPUB, np, SPACES);
        c.add(ri, DCTERMS.CREATED, vf.createLiteral(created), SPACES);
        loadNum(np);
    }

    /** Seeds a complete admin-authored member grant for {@code agent} (created at {@code d}). */
    private void seedMemberGrant(IRI agent, Date d) {
        extAttachment("att1", S, ROLE_X, PKH_A, ex("np_att"), OLD);
        runToFixpoint(AuthorityResolver.attachmentValidationUpdate(STATE, -1));
        roleDecl("rd1", ROLE_X, GEN.MEMBER_ROLE, GEN.HAS_INVERSE_PROPERTY, PRED, ex("np_rd"));
        extInstantiation("ri_m", S, agent, PRED, PKH_A, ex("np_m"), d);
    }

    /** Admin Alice attaches ROLE_X to S and declares it at {@code tier} with predicate PRED. */
    private void attachRoleX(IRI tier) {
        extAttachment("att1", S, ROLE_X, PKH_A, ex("np_att"), OLD);
        runToFixpoint(AuthorityResolver.attachmentValidationUpdate(STATE, -1));
        roleDecl("rd1", ROLE_X, tier, GEN.HAS_INVERSE_PROPERTY, PRED, ex("np_rd"));
    }

    private void seedObserverGrant(IRI agent, Date d) {
        extAttachment("att1", S, ROLE_X, PKH_A, ex("np_att"), OLD);
        runToFixpoint(AuthorityResolver.attachmentValidationUpdate(STATE, -1));
        roleDecl("rd1", ROLE_X, GEN.OBSERVER_ROLE, GEN.HAS_INVERSE_PROPERTY, PRED, ex("np_rd"));
        extInstantiation("ri_o", S, agent, PRED, PKH_A, ex("np_o"), d);
    }

    private void runMemberTier() {
        runToFixpoint(AuthorityResolver.nonAdminTierUpdate(
                STATE, -1, GEN.MEMBER_ROLE, AuthorityResolver.PUBLISHER_IS_ADMIN));
    }

    private void revocation(String name, IRI agent, IRI role, Literal pkh, Date created) {
        IRI r = ex(name);
        IRI np = ex(name + "_np");
        c.add(r, RDF.TYPE, SpacesVocab.ROLE_REVOCATION, SPACES);
        c.add(r, SpacesVocab.FOR_SPACE, S, SPACES);
        c.add(r, SpacesVocab.FOR_AGENT, agent, SPACES);
        c.add(r, SpacesVocab.REVOKED_ROLE, role, SPACES);
        c.add(r, SpacesVocab.PUBKEY_HASH, pkh, SPACES);
        c.add(r, SpacesVocab.VIA_NANOPUB, np, SPACES);
        c.add(r, DCTERMS.CREATED, vf.createLiteral(created), SPACES);
        loadNum(np);
    }

    private void detachment(String name, IRI role, Literal pkh, Date created) {
        IRI d = ex(name);
        IRI np = ex(name + "_np");
        c.add(d, RDF.TYPE, SpacesVocab.ROLE_DETACHMENT, SPACES);
        c.add(d, SpacesVocab.FOR_SPACE, S, SPACES);
        c.add(d, SpacesVocab.REVOKED_ROLE, role, SPACES);
        c.add(d, SpacesVocab.PUBKEY_HASH, pkh, SPACES);
        c.add(d, SpacesVocab.VIA_NANOPUB, np, SPACES);
        c.add(d, DCTERMS.CREATED, vf.createLiteral(created), SPACES);
        loadNum(np);
    }

    /** Gives an already-seeded admin RI a viaNanopub + an extraction-side dct:created source. */
    private void attachAdminSource(IRI adminRi, String npName, Date created) {
        IRI np = ex(npName);
        c.add(adminRi, SpacesVocab.VIA_NANOPUB, np, STATE);
        IRI src = ex(npName + "_src");
        c.add(src, SpacesVocab.VIA_NANOPUB, np, SPACES);
        c.add(src, DCTERMS.CREATED, vf.createLiteral(created), SPACES);
        loadNum(np);
    }

    /** An extraction-side admin grant ({@code gen:hasAdmin} instantiation) for space S. */
    private void extAdminGrant(String name, IRI agent, Literal pkh, Date created) {
        IRI ri = ex(name);
        IRI np = ex(name + "_np");
        c.add(ri, RDF.TYPE, GEN.ROLE_INSTANTIATION, SPACES);
        c.add(ri, SpacesVocab.FOR_SPACE, S, SPACES);
        c.add(ri, SpacesVocab.INVERSE_PROPERTY, GEN.HAS_ADMIN, SPACES);
        c.add(ri, SpacesVocab.FOR_AGENT, agent, SPACES);
        c.add(ri, SpacesVocab.PUBKEY_HASH, pkh, SPACES);
        c.add(ri, SpacesVocab.VIA_NANOPUB, np, SPACES);
        c.add(ri, DCTERMS.CREATED, vf.createLiteral(created), SPACES);
        loadNum(np);
    }

    private void adminRevocation(String name, IRI agent, Literal pkh, Date created) {
        revocation(name, agent, GEN.ADMIN_ROLE, pkh, created);
    }

    // ---------------- execution + assertions ----------------

    private void runToFixpoint(String update) {
        long before = c.size(STATE);
        while (true) {
            c.prepareUpdate(QueryLanguage.SPARQL, update).execute();
            long after = c.size(STATE);
            if (after <= before) break;
            before = after;
        }
    }

    private void executeUpdate(String update) {
        c.prepareUpdate(QueryLanguage.SPARQL, update).execute();
    }

    private boolean hasAssignment(IRI ref, IRI role) {
        return ask("?ra a gen:RoleAssignment ; npa:forSpaceRef <" + ref + "> ; gen:hasRole <" + role + "> .");
    }

    private boolean memberInRef(IRI agent) {
        return ask("?ri a gen:RoleInstantiation ; npa:forSpaceRef <" + R1 + "> ; npa:forAgent <" + agent + "> ."
                + " FILTER NOT EXISTS { ?ri npa:inverseProperty gen:hasAdmin }");
    }

    /** The published get-space-members ?validated EXISTS check, against the state graph. */
    private boolean memberValidated(IRI agent, IRI viaNp) {
        return ask("?vri a gen:RoleInstantiation ; npa:forSpaceRef <" + R1 + "> ;"
                + " npa:forAgent <" + agent + "> ; npa:viaNanopub <" + viaNp + "> ."
                + " FILTER NOT EXISTS { ?vri npa:inverseProperty gen:hasAdmin }");
    }

    private boolean adminInRef(IRI agent) {
        return ask("?ri a gen:RoleInstantiation ; npa:forSpaceRef <" + R1 + "> ; npa:forAgent <" + agent + "> ;"
                + " npa:inverseProperty gen:hasAdmin .");
    }

    private boolean ask(String pattern) {
        return c.prepareBooleanQuery(QueryLanguage.SPARQL, """
                PREFIX npa: <%1$s>
                PREFIX gen: <%2$s>
                ASK { GRAPH <%3$s> { %4$s } }
                """.formatted(NPA.NAMESPACE, GEN.NAMESPACE, STATE, pattern)).evaluate();
    }
}
