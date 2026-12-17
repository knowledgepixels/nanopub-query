package com.knowledgepixels.query;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Literal;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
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
 * A sub-space link is derived from the IRI only if the root definition of the child is
 * signed with a key that is approved for an admin of the parent (issue #296). Anybody can
 * publish a Space under any IRI, so the IRI alone must not make it a sub-space.
 */
class AuthorityResolverDerivedSubSpaceAuthorityTest {

    private static final ValueFactory vf = SimpleValueFactory.getInstance();
    private static final IRI STATE = SpacesVocab.forSpaceState(
            "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789", 7L);
    private static final IRI SPACES = SpacesVocab.SPACES_GRAPH;

    private static IRI npa(String ln) { return vf.createIRI(NPA.NAMESPACE, ln); }
    private static IRI ex(String ln)  { return vf.createIRI("https://example.org/", ln); }

    private static final IRI PARENT = ex("p");
    private static final IRI CHILD = ex("p/sub");
    private static final IRI PARENT_REF = ex("ref/parent");
    private static final IRI CHILD_REF = ex("ref/child");
    private static final IRI ALICE = ex("alice");      // admin of the parent
    private static final IRI MALLORY = ex("mallory");  // no role in the parent
    private static final Literal PKH_A = vf.createLiteral("pkhA");
    private static final Literal PKH_A2 = vf.createLiteral("pkhA2");
    private static final Literal PKH_M = vf.createLiteral("pkhM");
    private static final Literal PKH_X = vf.createLiteral("pkhX");   // approved for nobody

    private Repository repo;
    private RepositoryConnection c;

    @BeforeEach
    void setUp() {
        repo = new SailRepository(new MemoryStore());
        repo.init();
        c = repo.getConnection();
        account("acctA", ALICE, PKH_A);
        account("acctA2", ALICE, PKH_A2);
        account("acctM", MALLORY, PKH_M);
        c.add(PARENT_REF, SpacesVocab.SPACE_IRI, PARENT, SPACES);
        admin("adm_parent_alice", PARENT_REF, PARENT, ALICE);
    }

    @AfterEach
    void tearDown() {
        if (c != null) c.close();
        if (repo != null) repo.shutDown();
    }

    @Test
    void childSignedByAnAdminOfTheParent_isLinked() {
        child(CHILD_REF, PKH_A);
        derive();
        assertTrue(linked(CHILD_REF, PARENT_REF));
        assertTrue(edge(CHILD, npa("isSubSpaceOf"), PARENT), "the IRI-valued edge goes with it");
        assertTrue(ask("?l a npa:DerivedSubSpaceLink ; npa:childSpaceRef <" + CHILD_REF + "> ."));
    }

    @Test
    void childSignedWithAnotherKeyOfThatAdmin_isLinked() {
        child(CHILD_REF, PKH_A2);
        derive();
        assertTrue(linked(CHILD_REF, PARENT_REF));
    }

    @Test
    void childSignedByAnOutsider_isNotLinked() {
        child(CHILD_REF, PKH_M);
        derive();
        assertFalse(linked(CHILD_REF, PARENT_REF), "the IRI alone links nothing");
        assertFalse(edge(CHILD, npa("isSubSpaceOf"), PARENT));
        assertFalse(edge(PARENT, npa("hasSubSpace"), CHILD));
        assertFalse(ask("?l a npa:DerivedSubSpaceLink ."));
    }

    @Test
    void childThatNamesAnAdminOfTheParent_isNotLinked() {
        // Mallory signs the child and names Alice as its admin: an admin in common is not enough.
        child(CHILD_REF, PKH_M);
        c.add(ex("def_" + CHILD_REF.getLocalName()), SpacesVocab.HAS_ROOT_ADMIN, ALICE, SPACES);
        admin("adm_child_alice", CHILD_REF, CHILD, ALICE);
        derive();
        assertFalse(linked(CHILD_REF, PARENT_REF));
    }

    @Test
    void childSignedWithAKeyThatIsNotApproved_isNotLinked() {
        child(CHILD_REF, PKH_X);
        derive();
        assertFalse(linked(CHILD_REF, PARENT_REF));
    }

    @Test
    void laterDefinitionByAnAdminOfTheParent_doesNotLinkAnOutsidersChild() {
        // Only the root definition of the child counts, not a later definition of its ref.
        child(CHILD_REF, PKH_M);
        IRI later = ex("def_later");
        c.add(later, RDF.TYPE, SpacesVocab.SPACE_DEFINITION, SPACES);
        c.add(later, SpacesVocab.FOR_SPACE_REF, CHILD_REF, SPACES);
        c.add(later, SpacesVocab.VIA_NANOPUB, ex("np_later"), SPACES);
        c.add(later, SpacesVocab.PUBKEY_HASH, PKH_A, SPACES);
        derive();
        assertFalse(linked(CHILD_REF, PARENT_REF));
    }

    @Test
    void adminGrantThatArrivesLater_linksTheChildInThatCycle() {
        child(CHILD_REF, PKH_M);
        derive();
        assertFalse(linked(CHILD_REF, PARENT_REF));
        admin("adm_parent_mallory", PARENT_REF, PARENT, MALLORY);
        derive();
        assertTrue(linked(CHILD_REF, PARENT_REF), "the pass has no load-number filter");
    }

    @Test
    void checkIsPerRefPair() {
        // A second ref for the parent IRI, whose only admin is Mallory, and a child she signs.
        IRI parentRef2 = ex("ref/parent2");
        c.add(parentRef2, SpacesVocab.SPACE_IRI, PARENT, SPACES);
        admin("adm_parent2_mallory", parentRef2, PARENT, MALLORY);
        child(CHILD_REF, PKH_M);
        derive();
        assertFalse(linked(CHILD_REF, PARENT_REF), "not linked to the ref she holds no role in");
        assertTrue(linked(CHILD_REF, parentRef2), "linked to her own ref for that IRI");
    }

    // ---------------- helpers ----------------

    /** A child ref under the parent IRI whose root definition is signed with {@code pkh}. */
    private void child(IRI ref, Literal pkh) {
        IRI root = ex("np_root_" + ref.getLocalName());
        IRI def = ex("def_" + ref.getLocalName());
        c.add(ref, SpacesVocab.SPACE_IRI, CHILD, SPACES);
        c.add(ref, npa("hasIdPrefix"), PARENT, SPACES);
        c.add(ref, SpacesVocab.ROOT_NANOPUB, root, SPACES);
        c.add(def, RDF.TYPE, SpacesVocab.SPACE_DEFINITION, SPACES);
        c.add(def, SpacesVocab.FOR_SPACE_REF, ref, SPACES);
        c.add(def, SpacesVocab.VIA_NANOPUB, root, SPACES);
        c.add(def, SpacesVocab.PUBKEY_HASH, pkh, SPACES);
    }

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

    private void derive() {
        c.prepareUpdate(QueryLanguage.SPARQL, AuthorityResolver.subSpacePrefixFallbackUpdate(STATE)).execute();
    }

    private boolean linked(IRI childRef, IRI parentRef) {
        return edge(childRef, npa("isSubSpaceOf"), parentRef) && edge(parentRef, npa("hasSubSpace"), childRef);
    }

    private boolean edge(IRI s, IRI p, IRI o) {
        return c.hasStatement(s, p, o, false, STATE);
    }

    private boolean ask(String pattern) {
        return c.prepareBooleanQuery(QueryLanguage.SPARQL,
                "PREFIX npa: <" + NPA.NAMESPACE + "> PREFIX gen: <" + GEN.NAMESPACE + "> ASK { GRAPH <" + STATE + "> { " + pattern + " } }")
                .evaluate();
    }
}
