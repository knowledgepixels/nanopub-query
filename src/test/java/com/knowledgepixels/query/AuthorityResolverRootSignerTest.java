package com.knowledgepixels.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * The agent whose key signs a root definition is a root admin of that space ref, also where
 * the definition does not name them. The key can always retract the root definition, so its
 * agent holds the role that goes with that power. A root definition that names its signer
 * gives the same state as before. A root definition under a key that is approved for nobody
 * seeds no admin at all, so that only an admin can ever retract a root definition that counts.
 * A later definition keeps the ref alive only if a root admin signs it.
 */
class AuthorityResolverRootSignerTest {

    private static final ValueFactory vf = SimpleValueFactory.getInstance();
    private static final IRI STATE = SpacesVocab.forSpaceState(
            "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789", 1L);
    private static final IRI SPACES = SpacesVocab.SPACES_GRAPH;
    private static final IRI ADMINGRAPH = NPA.GRAPH;
    private static final IRI INVALIDATES = vf.createIRI("http://purl.org/nanopub/x/invalidates");

    private static IRI npa(String ln) { return vf.createIRI(NPA.NAMESPACE, ln); }
    private static IRI ex(String ln)  { return vf.createIRI("http://example.org/", ln); }

    private static final IRI S       = ex("space-S");
    private static final IRI R1      = ex("ref-R1");
    private static final IRI NP_ROOT = ex("np_root");
    private static final IRI DEF     = ex("def_root");
    private static final IRI ALICE   = ex("alice");   // named in the root definition
    private static final IRI BOB     = ex("bob");     // signs the root definition
    private static final IRI CAROL   = ex("carol");   // granted the admin role later
    private static final Literal PKH_A = vf.createLiteral("pkhA");
    private static final Literal PKH_B = vf.createLiteral("pkhB");
    private static final Literal PKH_C = vf.createLiteral("pkhC");
    private static final Literal PKH_X = vf.createLiteral("pkhX");   // approved for nobody
    private static final Date OLD = new Date(1_000_000L);
    private static final Date NEW = new Date(2_000_000L);

    private Repository repo;
    private RepositoryConnection c;

    @BeforeEach
    void setUp() {
        repo = new SailRepository(new MemoryStore());
        repo.init();
        c = repo.getConnection();
        accounts();
    }

    @AfterEach
    void tearDown() {
        if (c != null) c.close();
        if (repo != null) repo.shutDown();
    }

    @Test
    void signerNotNamed_isRootAdmin_andTheNamedAdminsAreListed() {
        rootDefinition(PKH_B, ALICE);
        build();
        assertTrue(implied(BOB), "Bob signed the root definition");
        assertTrue(admin(BOB), "the signer has an admin row");
        assertTrue(admin(ALICE), "the root definition is now a grant signed by an admin");
        assertEquals(1, adminRows(BOB), "one row for the signer");
    }

    @Test
    void signerNamed_givesNoMarker_andTheSameRowsAsTheAdminTierAlone() {
        rootDefinition(PKH_B, ALICE, BOB);
        build();
        long withRule = c.size(STATE);
        assertFalse(implied(BOB), "a named signer needs no marker");
        assertTrue(admin(BOB));
        assertTrue(admin(ALICE));

        resetState();
        runToFixpoint(AuthorityResolver.adminTierUpdate(STATE, -1));
        assertEquals(c.size(STATE), withRule, "the state is the one the admin tier alone gives");
    }

    @Test
    void keyThatIsNotApproved_impliesNobody() {
        rootDefinition(PKH_X, ALICE);
        build();
        assertFalse(ask("<" + R1 + "> npa:hasImpliedRootAdmin ?anyone ."), "no agent signs with this key");
        assertFalse(admin(BOB));
        assertFalse(admin(ALICE), "the root definition is signed by no admin, so it lists nobody");
    }

    @Test
    void keyThatIsNotApproved_seedsNobody() {
        rootDefinition(PKH_X, ALICE);
        adminGrant("grantA", ALICE, PKH_A, NEW);   // Alice names herself
        adminGrant("grantC", CAROL, PKH_A, NEW);   // and Carol
        build();
        assertFalse(admin(ALICE), "a root definition under a key without approval seeds no admin");
        assertFalse(admin(CAROL), "so the grants of the agents it names do not count");
        assertFalse(ask("?ri a gen:RoleInstantiation ; npa:forSpaceRef <" + R1 + "> ."), "the ref has no role at all");
    }

    @Test
    void keyThatIsApprovedLater_seedsInTheNextStateGraph() {
        rootDefinition(PKH_X, ALICE);
        adminGrant("grantC", CAROL, PKH_A, NEW);
        build();
        assertFalse(admin(CAROL));

        // A new trust state approves the key, and with it comes a new state graph.
        resetState();
        account("acctX", BOB, PKH_X);
        build();
        assertTrue(admin(BOB), "the signer is a root admin now");
        assertTrue(admin(ALICE), "and the root definition lists the admin it names");
        assertTrue(admin(CAROL), "whose grant counts");
    }

    @Test
    void grantsOfTheSignerCount() {
        rootDefinition(PKH_B, ALICE);
        adminGrant("grantC", CAROL, PKH_B, OLD);
        build();
        assertTrue(admin(CAROL), "Bob is an admin, so his grant counts");
    }

    @Test
    void signerCannotBeRevoked_fromScratchOrIncrementally() {
        rootDefinition(PKH_B, ALICE);
        // A later grant names Bob as well, so that the inline filter sees a candidate for him.
        adminGrant("grantB", BOB, PKH_A, OLD);
        adminRevocation("revB", BOB, PKH_A, NEW);     // by Alice, a root admin
        adminRevocation("revBself", BOB, PKH_B, NEW); // by Bob himself
        build();
        assertTrue(admin(BOB), "from scratch: a root admin is exempt");

        c.prepareUpdate(QueryLanguage.SPARQL, AuthorityResolver.adminRevocationDelete(STATE, -1)).execute();
        assertTrue(admin(BOB), "incrementally: a root admin is exempt");
    }

    @Test
    void signerCanRevokeAnAdmin() {
        rootDefinition(PKH_B, ALICE);
        adminGrant("grantC", CAROL, PKH_A, OLD);
        build();
        assertTrue(admin(CAROL), "precondition: Carol is an admin");

        adminRevocation("revC", CAROL, PKH_B, NEW);   // by Bob, root admin through his signature
        c.prepareUpdate(QueryLanguage.SPARQL, AuthorityResolver.adminRevocationDelete(STATE, -1)).execute();
        assertFalse(admin(CAROL), "incrementally: Bob's revocation counts");

        resetState();
        build();
        assertFalse(admin(CAROL), "from scratch: Bob's revocation counts");
    }

    @Test
    void retractedRootDefinition_givesNoRow() {
        rootDefinition(PKH_B, ALICE);
        invalidate(ex("np_retract"), NP_ROOT, PKH_B);
        build();
        assertFalse(admin(BOB), "the ref is not alive");
        assertFalse(admin(ALICE));
    }

    @Test
    void supersededRootDefinition_keepsTheSigner_untilTheLastDefinitionIsRetracted() {
        rootDefinition(PKH_B, ALICE);
        // A continuation revision by Alice supersedes the root nanopub and keeps the ref alive.
        IRI npCont = ex("np_cont");
        IRI defCont = ex("def_cont");
        c.add(defCont, RDF.TYPE, SpacesVocab.SPACE_DEFINITION, SPACES);
        c.add(defCont, SpacesVocab.FOR_SPACE_REF, R1, SPACES);
        c.add(defCont, SpacesVocab.VIA_NANOPUB, npCont, SPACES);
        c.add(defCont, SpacesVocab.PUBKEY_HASH, PKH_A, SPACES);
        loadNum(npCont);
        invalidate(npCont, NP_ROOT, PKH_B);
        build();
        assertTrue(admin(BOB), "the ref is alive through the continuation revision");

        // The incremental delete for the superseded root nanopub removes the row, and the
        // row step of the same cycle puts it back.
        c.prepareUpdate(QueryLanguage.SPARQL, AuthorityResolver.adminInvalidationDelete(STATE, -1)).execute();
        assertFalse(admin(BOB), "precondition: the row hangs on the root nanopub");
        runToFixpoint(AuthorityResolver.impliedRootAdminRowUpdate(STATE));
        assertTrue(admin(BOB), "the row is back while the ref is alive");

        // Retracting the continuation leaves no live definition.
        invalidate(ex("np_retract_cont"), npCont, PKH_A);
        c.prepareUpdate(QueryLanguage.SPARQL, AuthorityResolver.impliedRootAdminDeadRefDelete(STATE)).execute();
        assertFalse(admin(BOB), "the ref is dead, so the signer's row goes");
        runToFixpoint(AuthorityResolver.impliedRootAdminRowUpdate(STATE));
        assertFalse(admin(BOB), "and it does not come back");
    }

    @Test
    void laterDefinitionByAnotherKey_impliesNothing() {
        rootDefinition(PKH_B, ALICE);
        IRI npLater = ex("np_later");
        IRI defLater = ex("def_later");
        c.add(defLater, RDF.TYPE, SpacesVocab.SPACE_DEFINITION, SPACES);
        c.add(defLater, SpacesVocab.FOR_SPACE_REF, R1, SPACES);
        c.add(defLater, SpacesVocab.VIA_NANOPUB, npLater, SPACES);
        c.add(defLater, SpacesVocab.PUBKEY_HASH, PKH_C, SPACES);
        loadNum(npLater);
        build();
        assertFalse(implied(CAROL), "only the root definition's signer is implied");
        assertFalse(admin(CAROL));
    }

    @Test
    void laterDefinitionByAnOutsider_doesNotKeepTheRefAlive() {
        rootDefinition(PKH_B, ALICE);
        laterDefinition("later", PKH_C);                      // Carol holds no role
        invalidate(ex("np_retract"), NP_ROOT, PKH_B);         // Bob retracts the root definition
        build();
        assertFalse(admin(BOB), "an outsider cannot bring the ref back");
        assertFalse(admin(ALICE));
        assertFalse(ask("?ri a gen:RoleInstantiation ; npa:forSpaceRef <" + R1 + "> ."), "the ref has no role at all");
    }

    @Test
    void laterDefinitionByAnAdminWhoIsNoRootAdmin_doesNotKeepTheRefAlive() {
        rootDefinition(PKH_B, ALICE);
        adminGrant("grantC", CAROL, PKH_B, OLD);              // Carol is an admin by a grant
        laterDefinition("later", PKH_C);
        invalidate(ex("np_retract"), NP_ROOT, PKH_B);
        build();
        assertFalse(admin(CAROL), "only root admins keep a ref alive, so the closure cannot hold itself up");
        assertFalse(admin(BOB));
    }

    @Test
    void laterDefinitionByANamedRootAdmin_keepsTheRefAlive() {
        rootDefinition(PKH_B, ALICE);
        laterDefinition("later", PKH_A);                      // Alice is named in the root definition
        invalidate(ex("np_retract"), NP_ROOT, PKH_B);
        build();
        assertTrue(admin(BOB), "the signer stays a root admin while the ref is alive");
    }

    @Test
    void laterDefinitionUnderAnotherKeyOfTheSigner_keepsTheRefAlive() {
        account("acctB2", BOB, PKH_X);                        // a second approved key of Bob
        rootDefinition(PKH_B, ALICE);
        laterDefinition("later", PKH_X);
        invalidate(ex("np_retract"), NP_ROOT, PKH_B);
        build();
        assertTrue(admin(BOB));
    }

    @Test
    void outsiderDefinitionNextToALiveOne_changesNothing_alsoAfterItsRetraction() {
        rootDefinition(PKH_B, ALICE);
        build();
        long before = c.size(STATE);
        laterDefinition("later", PKH_C);
        resetState();
        build();
        assertEquals(before, c.size(STATE), "a later definition by an outsider adds nothing");
        invalidate(ex("np_retract_later"), ex("later_np"), PKH_C);
        resetState();
        build();
        assertEquals(before, c.size(STATE), "and its retraction takes nothing away");
    }

    // ---------------- helpers ----------------

    /**
     * A later definition of the ref, signed with {@code pkh}. It carries no admin rows of its
     * own, so of the root admins only the signer of the root definition has a row once the
     * root nanopub is invalidated.
     */
    private void laterDefinition(String name, Literal pkh) {
        IRI def = ex(name);
        IRI np = ex(name + "_np");
        c.add(def, RDF.TYPE, SpacesVocab.SPACE_DEFINITION, SPACES);
        c.add(def, SpacesVocab.FOR_SPACE_REF, R1, SPACES);
        c.add(def, SpacesVocab.VIA_NANOPUB, np, SPACES);
        c.add(def, SpacesVocab.PUBKEY_HASH, pkh, SPACES);
        loadNum(np);
    }

    /** Full-build order of the admin tier: marker, signer row, then the closure. */
    private void build() {
        runToFixpoint(AuthorityResolver.impliedRootAdminMarkUpdate(STATE, -1));
        runToFixpoint(AuthorityResolver.impliedRootAdminRowUpdate(STATE));
        runToFixpoint(AuthorityResolver.adminTierUpdate(STATE, -1));
    }

    private void accounts() {
        account("acctA", ALICE, PKH_A);
        account("acctB", BOB, PKH_B);
        account("acctC", CAROL, PKH_C);
    }

    private void account(String name, IRI agent, Literal pkh) {
        IRI a = ex(name);
        c.add(a, RDF.TYPE, npa("AccountState"), STATE);
        c.add(a, npa("agent"), agent, STATE);
        c.add(a, npa("pubkey"), pkh, STATE);
    }

    private void loadNum(IRI np) { c.add(np, npa("hasLoadNumber"), vf.createLiteral(0L), ADMINGRAPH); }

    /** What the extractor writes for a root definition of S signed with {@code pkh}. */
    private void rootDefinition(Literal pkh, IRI... namedAdmins) {
        c.add(R1, RDF.TYPE, SpacesVocab.SPACE_REF, SPACES);
        c.add(R1, SpacesVocab.SPACE_IRI, S, SPACES);
        c.add(R1, SpacesVocab.ROOT_NANOPUB, NP_ROOT, SPACES);
        c.add(DEF, RDF.TYPE, SpacesVocab.SPACE_DEFINITION, SPACES);
        c.add(DEF, SpacesVocab.FOR_SPACE_REF, R1, SPACES);
        c.add(DEF, SpacesVocab.VIA_NANOPUB, NP_ROOT, SPACES);
        c.add(DEF, SpacesVocab.PUBKEY_HASH, pkh, SPACES);
        c.add(DEF, DCTERMS.CREATED, vf.createLiteral(OLD), SPACES);
        IRI ri = ex("ri_root");
        c.add(ri, RDF.TYPE, GEN.ROLE_INSTANTIATION, SPACES);
        c.add(ri, SpacesVocab.FOR_SPACE, S, SPACES);
        c.add(ri, SpacesVocab.INVERSE_PROPERTY, GEN.HAS_ADMIN, SPACES);
        c.add(ri, SpacesVocab.PUBKEY_HASH, pkh, SPACES);
        c.add(ri, SpacesVocab.VIA_NANOPUB, NP_ROOT, SPACES);
        c.add(ri, DCTERMS.CREATED, vf.createLiteral(OLD), SPACES);
        for (IRI admin : namedAdmins) {
            c.add(DEF, SpacesVocab.HAS_ROOT_ADMIN, admin, SPACES);
            c.add(ri, SpacesVocab.FOR_AGENT, admin, SPACES);
        }
        loadNum(NP_ROOT);
    }

    private void adminGrant(String name, IRI agent, Literal pkh, Date created) {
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
        IRI r = ex(name);
        IRI np = ex(name + "_np");
        c.add(r, RDF.TYPE, SpacesVocab.ROLE_REVOCATION, SPACES);
        c.add(r, SpacesVocab.FOR_SPACE, S, SPACES);
        c.add(r, SpacesVocab.FOR_AGENT, agent, SPACES);
        c.add(r, SpacesVocab.REVOKED_ROLE, GEN.ADMIN_ROLE, SPACES);
        c.add(r, SpacesVocab.PUBKEY_HASH, pkh, SPACES);
        c.add(r, SpacesVocab.VIA_NANOPUB, np, SPACES);
        c.add(r, DCTERMS.CREATED, vf.createLiteral(created), SPACES);
        loadNum(np);
    }

    /** A same-key {@code npx:invalidates} of {@code target} by {@code inv}. */
    private void invalidate(IRI inv, IRI target, Literal pkh) {
        c.add(inv, INVALIDATES, target, ADMINGRAPH);
        c.add(inv, npa("hasLoadNumber"), vf.createLiteral(0L), ADMINGRAPH);
        c.add(inv, NPA.HAS_VALID_SIGNATURE_FOR_PUBLIC_KEY_HASH, pkh, ADMINGRAPH);
        c.add(target, NPA.HAS_VALID_SIGNATURE_FOR_PUBLIC_KEY_HASH, pkh, ADMINGRAPH);
    }

    /** Drops everything derived, keeping the mirrored trust rows. */
    private void resetState() {
        c.clear(STATE);
        accounts();
    }

    private void runToFixpoint(String update) {
        long before = c.size(STATE);
        while (true) {
            c.prepareUpdate(QueryLanguage.SPARQL, update).execute();
            long after = c.size(STATE);
            if (after <= before) break;
            before = after;
        }
    }

    private boolean admin(IRI agent) {
        return ask("?ri a gen:RoleInstantiation ; npa:forSpaceRef <" + R1 + "> ; npa:forAgent <" + agent + "> ;"
                + " npa:inverseProperty gen:hasAdmin .");
    }

    private boolean implied(IRI agent) {
        return ask("<" + R1 + "> npa:hasImpliedRootAdmin <" + agent + "> .");
    }

    private long adminRows(IRI agent) {
        try (var result = c.prepareTupleQuery(QueryLanguage.SPARQL, """
                PREFIX npa: <%1$s>
                PREFIX gen: <%2$s>
                SELECT (COUNT(DISTINCT ?ri) AS ?n) WHERE { GRAPH <%3$s> {
                  ?ri a gen:RoleInstantiation ; npa:forSpaceRef <%4$s> ; npa:forAgent <%5$s> ;
                      npa:inverseProperty gen:hasAdmin .
                } }
                """.formatted(NPA.NAMESPACE, GEN.NAMESPACE, STATE, R1, agent)).evaluate()) {
            return ((Literal) result.next().getValue("n")).longValue();
        }
    }

    private boolean ask(String pattern) {
        return c.prepareBooleanQuery(QueryLanguage.SPARQL, """
                PREFIX npa: <%1$s>
                PREFIX gen: <%2$s>
                ASK { GRAPH <%3$s> { %4$s } }
                """.formatted(NPA.NAMESPACE, GEN.NAMESPACE, STATE, pattern)).evaluate();
    }
}
