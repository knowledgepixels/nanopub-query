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
 * A nanopublication that is the root definition of its own Space T and also refers to the
 * root definition of another Space S must not make its admins root admins of S.
 */
class AuthorityResolverForeignRootTest {

    private static final ValueFactory vf = SimpleValueFactory.getInstance();
    private static final IRI STATE = SpacesVocab.forSpaceState(
            "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789", 1L);
    private static final IRI SPACES = SpacesVocab.SPACES_GRAPH;
    private static final IRI ADMINGRAPH = NPA.GRAPH;

    private static IRI npa(String ln) { return vf.createIRI(NPA.NAMESPACE, ln); }
    private static IRI ex(String ln)  { return vf.createIRI("http://example.org/", ln); }

    private static final IRI S = ex("space-S");
    private static final IRI T = ex("space-T");
    private static final IRI REF_S = ex("ref-S");
    private static final IRI REF_T = ex("ref-T");
    private static final IRI NP_S = ex("np_rootS");
    private static final IRI NP_M = ex("np_mallory");
    private static final IRI ALICE = ex("alice");
    private static final IRI MALLORY = ex("mallory");
    private static final Literal PKH_A = vf.createLiteral("pkhA");
    private static final Literal PKH_M = vf.createLiteral("pkhM");
    private static final Date OLD = new Date(1_000_000L);
    private static final Date NEW = new Date(2_000_000L);

    private Repository repo;
    private RepositoryConnection c;

    @BeforeEach
    void setUp() {
        repo = new SailRepository(new MemoryStore());
        repo.init();
        c = repo.getConnection();
        account("acctA", ALICE, PKH_A);
        account("acctM", MALLORY, PKH_M);
    }

    @AfterEach
    void tearDown() {
        if (c != null) c.close();
        if (repo != null) repo.shutDown();
    }

    @Test
    void ownSpaceOnly_control() {
        aliceRoot();
        build();
        assertTrue(admin(REF_S, ALICE));
        assertFalse(admin(REF_S, MALLORY));
    }

    @Test
    void definitionOfAnotherSpace_doesNotSeedRootAdminsHere() {
        aliceRoot();
        // What the extractor writes for one nanopublication by Mallory with
        //   <S> gen:hasRootDefinition <np_rootS> .  <T> gen:hasRootDefinition this: .
        //   <T> gen:hasAdmin <mallory> .
        IRI def = ex("def_mallory");
        c.add(REF_T, RDF.TYPE, SpacesVocab.SPACE_REF, SPACES);
        c.add(REF_T, SpacesVocab.SPACE_IRI, T, SPACES);
        c.add(REF_T, SpacesVocab.ROOT_NANOPUB, NP_M, SPACES);
        c.add(def, RDF.TYPE, SpacesVocab.SPACE_DEFINITION, SPACES);
        c.add(def, SpacesVocab.FOR_SPACE_REF, REF_S, SPACES);
        c.add(def, SpacesVocab.FOR_SPACE_REF, REF_T, SPACES);
        c.add(def, SpacesVocab.VIA_NANOPUB, NP_M, SPACES);
        c.add(def, SpacesVocab.PUBKEY_HASH, PKH_M, SPACES);
        c.add(def, DCTERMS.CREATED, vf.createLiteral(NEW), SPACES);
        c.add(def, SpacesVocab.HAS_ROOT_ADMIN, MALLORY, SPACES);
        IRI ri = ex("ri_mallory");
        c.add(ri, RDF.TYPE, GEN.ROLE_INSTANTIATION, SPACES);
        c.add(ri, SpacesVocab.FOR_SPACE, S, SPACES);
        c.add(ri, SpacesVocab.FOR_SPACE, T, SPACES);
        c.add(ri, SpacesVocab.INVERSE_PROPERTY, GEN.HAS_ADMIN, SPACES);
        c.add(ri, SpacesVocab.FOR_AGENT, MALLORY, SPACES);
        c.add(ri, SpacesVocab.PUBKEY_HASH, PKH_M, SPACES);
        c.add(ri, SpacesVocab.VIA_NANOPUB, NP_M, SPACES);
        c.add(ri, DCTERMS.CREATED, vf.createLiteral(NEW), SPACES);
        loadNum(NP_M);
        build();
        assertTrue(admin(REF_S, ALICE));
        assertTrue(admin(REF_T, MALLORY), "Mallory is an admin of her own Space");
        assertFalse(admin(REF_S, MALLORY), "Mallory must not become an admin of Alice's Space");
    }

    private void aliceRoot() {
        IRI def = ex("def_rootS");
        c.add(REF_S, RDF.TYPE, SpacesVocab.SPACE_REF, SPACES);
        c.add(REF_S, SpacesVocab.SPACE_IRI, S, SPACES);
        c.add(REF_S, SpacesVocab.ROOT_NANOPUB, NP_S, SPACES);
        c.add(def, RDF.TYPE, SpacesVocab.SPACE_DEFINITION, SPACES);
        c.add(def, SpacesVocab.FOR_SPACE_REF, REF_S, SPACES);
        c.add(def, SpacesVocab.VIA_NANOPUB, NP_S, SPACES);
        c.add(def, SpacesVocab.PUBKEY_HASH, PKH_A, SPACES);
        c.add(def, DCTERMS.CREATED, vf.createLiteral(OLD), SPACES);
        c.add(def, SpacesVocab.HAS_ROOT_ADMIN, ALICE, SPACES);
        IRI ri = ex("ri_rootS");
        c.add(ri, RDF.TYPE, GEN.ROLE_INSTANTIATION, SPACES);
        c.add(ri, SpacesVocab.FOR_SPACE, S, SPACES);
        c.add(ri, SpacesVocab.INVERSE_PROPERTY, GEN.HAS_ADMIN, SPACES);
        c.add(ri, SpacesVocab.FOR_AGENT, ALICE, SPACES);
        c.add(ri, SpacesVocab.PUBKEY_HASH, PKH_A, SPACES);
        c.add(ri, SpacesVocab.VIA_NANOPUB, NP_S, SPACES);
        c.add(ri, DCTERMS.CREATED, vf.createLiteral(OLD), SPACES);
        loadNum(NP_S);
    }

    private void build() {
        runToFixpoint(AuthorityResolver.impliedRootAdminMarkUpdate(STATE, -1));
        runToFixpoint(AuthorityResolver.impliedRootAdminRowUpdate(STATE));
        runToFixpoint(AuthorityResolver.adminTierUpdate(STATE, -1));
    }

    private void account(String name, IRI agent, Literal pkh) {
        IRI a = ex(name);
        c.add(a, RDF.TYPE, npa("AccountState"), STATE);
        c.add(a, npa("agent"), agent, STATE);
        c.add(a, npa("pubkey"), pkh, STATE);
    }

    private void loadNum(IRI np) { c.add(np, npa("hasLoadNumber"), vf.createLiteral(0L), ADMINGRAPH); }

    private void runToFixpoint(String update) {
        long before = c.size(STATE);
        while (true) {
            c.prepareUpdate(QueryLanguage.SPARQL, update).execute();
            long after = c.size(STATE);
            if (after <= before) break;
            before = after;
        }
    }

    private boolean admin(IRI ref, IRI agent) {
        return c.prepareBooleanQuery(QueryLanguage.SPARQL, """
                PREFIX npa: <%1$s>
                PREFIX gen: <%2$s>
                ASK { GRAPH <%3$s> { ?ri a gen:RoleInstantiation ; npa:forSpaceRef <%4$s> ; npa:forAgent <%5$s> ;
                      npa:inverseProperty gen:hasAdmin . } }
                """.formatted(NPA.NAMESPACE, GEN.NAMESPACE, STATE, ref, agent)).evaluate();
    }
}
