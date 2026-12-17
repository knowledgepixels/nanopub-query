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
 * An admin revocation must give the same result whether the admin tier is built from scratch
 * or the revocation is applied to an already materialized state. The alias edge is derived
 * <em>after</em> the admin tier, so a revocation naming the space by an {@code owl:sameAs}
 * alias IRI cannot be allowed to decide an admin revocation: it is inert in both paths. Only
 * a revocation naming the ref's own Space IRI takes effect.
 */
class AuthorityResolverAliasAdminRevocationTest {

    private static final ValueFactory vf = SimpleValueFactory.getInstance();
    private static final IRI STATE = SpacesVocab.forSpaceState(
            "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789", 1L);
    private static final IRI SPACES = SpacesVocab.SPACES_GRAPH;
    private static final IRI ADMINGRAPH = NPA.GRAPH;

    private static IRI npa(String ln) { return vf.createIRI(NPA.NAMESPACE, ln); }
    private static IRI ex(String ln)  { return vf.createIRI("http://example.org/", ln); }

    private static final IRI S      = ex("space-S");        // canonical IRI of the ref
    private static final IRI S_ALT  = ex("space-S-alias");  // alias IRI
    private static final IRI R1     = ex("ref-R1");
    private static final IRI ALICE  = ex("alice");          // plain admin, granted by Dave
    private static final IRI DAVE   = ex("dave");           // root admin
    private static final Literal PKH_A = vf.createLiteral("pkhA");
    private static final Literal PKH_D = vf.createLiteral("pkhD");
    private static final Date OLD = new Date(1_000_000L);
    private static final Date NEW = new Date(2_000_000L);

    private Repository repo;
    private RepositoryConnection c;

    @BeforeEach
    void setUp() {
        repo = new SailRepository(new MemoryStore());
        repo.init();
        c = repo.getConnection();
        // Trust state.
        account("acctA", ALICE, PKH_A);
        account("acctD", DAVE, PKH_D);
        // Extraction graph: a live ref R1 of S with root admin Dave.
        c.add(R1, SpacesVocab.SPACE_IRI, S, SPACES);
        c.add(ex("def_R1"), RDF.TYPE, SpacesVocab.SPACE_DEFINITION, SPACES);
        c.add(ex("def_R1"), SpacesVocab.FOR_SPACE_REF, R1, SPACES);
        c.add(ex("def_R1"), SpacesVocab.HAS_ROOT_ADMIN, DAVE, SPACES);
        c.add(ex("def_R1"), SpacesVocab.PUBKEY_HASH, PKH_D, SPACES);   // Dave signs it
        c.add(ex("def_R1"), SpacesVocab.VIA_NANOPUB, ex("np_def"), SPACES);
        c.add(R1, SpacesVocab.ROOT_NANOPUB, ex("np_def"), SPACES);
        // Dave affirms himself and grants Alice the admin role.
        adminGrant("grantD", DAVE, PKH_D, OLD);
        adminGrant("grantA", ALICE, PKH_D, OLD);
        // Dave declares S_ALT an alias of S.
        IRI decl = ex("aliasDecl");
        c.add(decl, RDF.TYPE, SpacesVocab.SPACE_ALIAS_DECLARATION, SPACES);
        c.add(decl, SpacesVocab.CANONICAL_SPACE, S, SPACES);
        c.add(decl, SpacesVocab.ALIAS_SPACE, S_ALT, SPACES);
        c.add(decl, SpacesVocab.PUBKEY_HASH, PKH_D, SPACES);
        c.add(decl, SpacesVocab.VIA_NANOPUB, ex("aliasDecl_np"), SPACES);
        loadNum(ex("aliasDecl_np"));
    }

    @AfterEach
    void tearDown() {
        if (c != null) c.close();
        if (repo != null) repo.shutDown();
    }

    /** Full-build order: admin tier to fixed point, then the alias admit pass. */
    private void buildFromScratch() {
        runToFixpoint(AuthorityResolver.adminTierUpdate(STATE, -1));
        runToFixpoint(AuthorityResolver.aliasAdmitUpdate(STATE, -1));
    }

    @Test
    void control_revocationNamingTheCanonicalIri_agreesInBothPaths() {
        adminRevocation("revA", S, ALICE, PKH_D, NEW);
        buildFromScratch();
        boolean fromScratch = adminInRef(ALICE);
        // Incremental path: state was built before the revocation existed.
        resetState();
        withoutRevocations(this::buildFromScratch);
        c.prepareUpdate(QueryLanguage.SPARQL, AuthorityResolver.adminRevocationDelete(STATE, -1)).execute();
        boolean incremental = adminInRef(ALICE);

        assertFalse(fromScratch, "from scratch: Alice is revoked");
        assertFalse(incremental, "incremental: Alice is revoked");
    }

    @Test
    void revocationNamingAnAliasIri_isInertInBothPaths() {
        adminRevocation("revA", S_ALT, ALICE, PKH_D, NEW);
        buildFromScratch();
        assertTrue(aliasEdge(), "precondition: the alias is admitted");
        boolean fromScratch = adminInRef(ALICE);

        resetState();
        withoutRevocations(this::buildFromScratch);
        c.prepareUpdate(QueryLanguage.SPARQL, AuthorityResolver.adminRevocationDelete(STATE, -1)).execute();
        boolean incremental = adminInRef(ALICE);

        assertEquals(incremental, fromScratch,
                "the same records must give the same admin set from scratch (Alice admin: "
                        + fromScratch + ") and incrementally (Alice admin: " + incremental + ")");
        assertTrue(fromScratch, "an alias-named admin revocation is inert");
    }

    // ---------------- helpers ----------------

    private void account(String name, IRI agent, Literal pkh) {
        IRI a = ex(name);
        c.add(a, RDF.TYPE, npa("AccountState"), STATE);
        c.add(a, npa("agent"), agent, STATE);
        c.add(a, npa("pubkey"), pkh, STATE);
    }

    private void loadNum(IRI np) { c.add(np, npa("hasLoadNumber"), vf.createLiteral(0L), ADMINGRAPH); }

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

    private void adminRevocation(String name, IRI namedSpace, IRI agent, Literal pkh, Date created) {
        IRI r = ex(name);
        IRI np = ex(name + "_np");
        c.add(r, RDF.TYPE, SpacesVocab.ROLE_REVOCATION, SPACES);
        c.add(r, SpacesVocab.FOR_SPACE, namedSpace, SPACES);
        c.add(r, SpacesVocab.FOR_AGENT, agent, SPACES);
        c.add(r, SpacesVocab.REVOKED_ROLE, GEN.ADMIN_ROLE, SPACES);
        c.add(r, SpacesVocab.PUBKEY_HASH, pkh, SPACES);
        c.add(r, SpacesVocab.VIA_NANOPUB, np, SPACES);
        c.add(r, DCTERMS.CREATED, vf.createLiteral(created), SPACES);
        loadNum(np);
    }

    /** Drops everything derived, keeping the mirrored trust rows. */
    private void resetState() {
        c.clear(STATE);
        account("acctA", ALICE, PKH_A);
        account("acctD", DAVE, PKH_D);
    }

    /** Runs {@code build} as if the revocation had not arrived yet, then puts it back. */
    private void withoutRevocations(Runnable build) {
        var saved = new java.util.ArrayList<org.eclipse.rdf4j.model.Statement>();
        try (var it = c.getStatements(ex("revA"), null, null, SPACES)) {
            it.forEach(saved::add);
        }
        c.remove(ex("revA"), null, null, SPACES);
        build.run();
        c.add(saved, SPACES);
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

    private boolean adminInRef(IRI agent) {
        return ask("?ri a gen:RoleInstantiation ; npa:forSpaceRef <" + R1 + "> ; npa:forAgent <" + agent + "> ;"
                + " npa:inverseProperty gen:hasAdmin .");
    }

    private boolean aliasEdge() {
        return ask("<" + S_ALT + "> npa:sameAsSpace <" + R1 + "> .");
    }

    private boolean ask(String pattern) {
        return c.prepareBooleanQuery(QueryLanguage.SPARQL, """
                PREFIX npa: <%1$s>
                PREFIX gen: <%2$s>
                ASK { GRAPH <%3$s> { %4$s } }
                """.formatted(NPA.NAMESPACE, GEN.NAMESPACE, STATE, pattern)).evaluate();
    }
}
