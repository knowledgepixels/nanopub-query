package com.knowledgepixels.query;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import java.util.TreeSet;

import javax.xml.datatype.DatatypeFactory;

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
 * The roles of an assigned preset come from the latest version of the preset that is signed
 * with the key of the version the assignment names. Anybody can publish a nanopub that
 * declares itself a version of somebody else's preset, and such a version must change no
 * attached role of a space.
 */
class AuthorityResolverPresetVersionTest {

    private static final ValueFactory vf = SimpleValueFactory.getInstance();
    private static final IRI STATE = SpacesVocab.forSpaceState(
            "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789", 7L);
    private static final IRI SPACES = SpacesVocab.SPACES_GRAPH;
    private static final String EX = "https://example.org/";

    private static IRI npa(String ln) { return vf.createIRI(NPA.NAMESPACE, ln); }
    private static IRI ex(String ln)  { return vf.createIRI(EX, ln); }

    private static final IRI SPACE = ex("space1");
    private static final IRI REF = ex("ref/space1");
    private static final IRI ADMIN = ex("admin");
    private static final Literal ADMIN_KEY = vf.createLiteral("pkh-admin");
    private static final Literal AUTHOR_KEY = vf.createLiteral("pkh-author");       // signs the preset
    private static final Literal OUTSIDER_KEY = vf.createLiteral("pkh-outsider");

    private static final IRI NP_V1 = ex("np/RAv1");
    private static final IRI NP_V2 = ex("np/RAv2");
    private static final IRI NP_EVIL = ex("np/RAevil");
    private static final IRI KIND = ex("np/RAv1/preset");            // introduced by the first version
    private static final IRI NODE_V1 = ex("np/RAv1/presetVersion");
    private static final IRI NODE_V2 = ex("np/RAv2/presetVersion");
    private static final IRI NODE_EVIL = ex("np/RAevil/presetVersion");

    private static final IRI ROLE_A = ex("role/a");
    private static final IRI ROLE_B = ex("role/b");
    private static final IRI ROLE_EVIL = ex("role/evil");

    private Repository repo;
    private RepositoryConnection c;

    @BeforeEach
    void setUp() {
        repo = new SailRepository(new MemoryStore());
        repo.init();
        c = repo.getConnection();
        // Trust state and the admin of the space.
        IRI acct = ex("acct/admin");
        c.add(acct, RDF.TYPE, npa("AccountState"), STATE);
        c.add(acct, npa("agent"), ADMIN, STATE);
        c.add(acct, npa("pubkey"), ADMIN_KEY, STATE);
        c.add(REF, SpacesVocab.SPACE_IRI, SPACE, SPACES);
        IRI adminRI = ex("ri/admin");
        c.add(adminRI, RDF.TYPE, GEN.ROLE_INSTANTIATION, STATE);
        c.add(adminRI, npa("forSpaceRef"), REF, STATE);
        c.add(adminRI, npa("inverseProperty"), GEN.HAS_ADMIN, STATE);
        c.add(adminRI, npa("forAgent"), ADMIN, STATE);
        // The first version of the preset, with role A.
        declaration("pd/v1", NP_V1, NODE_V1, KIND, AUTHOR_KEY, "2026-01-01T00:00:00Z", ROLE_A);
    }

    @AfterEach
    void tearDown() {
        if (c != null) c.close();
        if (repo != null) repo.shutDown();
    }

    @Test
    void assignedVersion_attachesItsRoles() {
        assign(NODE_V1);
        assertEquals(Set.of(ROLE_A.stringValue()), attachedRoles());
    }

    @Test
    void newerVersionUnderTheSameKey_replacesTheRoles() {
        declaration("pd/v2", NP_V2, NODE_V2, KIND, AUTHOR_KEY, "2026-02-01T00:00:00Z", ROLE_B);
        assign(NODE_V1);
        assertEquals(Set.of(ROLE_B.stringValue()), attachedRoles(), "the latest version of the same signer wins");
    }

    @Test
    void newerVersionUnderAnotherKey_isIgnored() {
        declaration("pd/evil", NP_EVIL, NODE_EVIL, KIND, OUTSIDER_KEY, "2026-03-01T00:00:00Z", ROLE_EVIL);
        assign(NODE_V1);
        assertEquals(Set.of(ROLE_A.stringValue()), attachedRoles(),
                "an outsider's version neither removes a role nor adds one");
    }

    @Test
    void newerVersionUnderAnotherKeyWithoutRoles_removesNothing() {
        declaration("pd/evil", NP_EVIL, NODE_EVIL, KIND, OUTSIDER_KEY, "2026-03-01T00:00:00Z");
        assign(NODE_V1);
        assertEquals(Set.of(ROLE_A.stringValue()), attachedRoles());
    }

    @Test
    void declarationThatClaimsToBeAVersionOfTheAssignedNode_isIgnored() {
        // The outsider names the assigned version node itself as what it is a version of.
        declaration("pd/evil", NP_EVIL, NODE_EVIL, NODE_V1, OUTSIDER_KEY, "2026-03-01T00:00:00Z", ROLE_EVIL);
        assign(NODE_V1);
        assertEquals(Set.of(ROLE_A.stringValue()), attachedRoles());
    }

    @Test
    void assignmentThatNamesTheKind_followsTheSignerOfTheFirstVersion() {
        declaration("pd/v2", NP_V2, NODE_V2, KIND, AUTHOR_KEY, "2026-02-01T00:00:00Z", ROLE_B);
        declaration("pd/evil", NP_EVIL, NODE_EVIL, KIND, OUTSIDER_KEY, "2026-03-01T00:00:00Z", ROLE_EVIL);
        assign(KIND);
        assertEquals(Set.of(ROLE_B.stringValue()), attachedRoles());
    }

    @Test
    void assignmentOfTheOutsidersOwnVersion_attachesItsRoles() {
        // An admin who assigns the other version by name has chosen it.
        declaration("pd/evil", NP_EVIL, NODE_EVIL, KIND, OUTSIDER_KEY, "2026-03-01T00:00:00Z", ROLE_EVIL);
        assign(NODE_EVIL);
        assertEquals(Set.of(ROLE_EVIL.stringValue()), attachedRoles());
    }

    // ---------------- helpers ----------------

    /** What the extractor writes for a preset version: lookup keys for its node and its kind. */
    private void declaration(String id, IRI np, IRI node, IRI kind, Literal key, String created, IRI... roles) {
        IRI pd = ex(id);
        c.add(pd, RDF.TYPE, SpacesVocab.PRESET_DECLARATION, SPACES);
        c.add(pd, SpacesVocab.PRESET_KIND, kind, SPACES);
        c.add(pd, SpacesVocab.OF_PRESET, node, SPACES);
        c.add(pd, SpacesVocab.OF_PRESET, kind, SPACES);
        c.add(pd, SpacesVocab.APPLIES_TO_INSTANCES_OF, GEN.SPACE, SPACES);
        c.add(pd, SpacesVocab.VIA_NANOPUB, np, SPACES);
        c.add(pd, SpacesVocab.PUBKEY_HASH, key, SPACES);
        c.add(pd, DCTERMS.CREATED, date(created), SPACES);
        for (IRI role : roles) {
            c.add(pd, SpacesVocab.PRESET_ROLE, role, SPACES);
        }
    }

    /** An active assignment of {@code preset} to the space, signed by its admin, then the resolver step. */
    private void assign(IRI preset) {
        IRI pa = ex("pa/1");
        IRI np = ex("np/RAassign");
        c.add(pa, RDF.TYPE, SpacesVocab.PRESET_ASSIGNMENT, SPACES);
        c.add(pa, SpacesVocab.OF_PRESET, preset, SPACES);
        c.add(pa, SpacesVocab.FOR_RESOURCE, SPACE, SPACES);
        c.add(pa, SpacesVocab.IS_ACTIVATED, vf.createLiteral(true), SPACES);
        c.add(pa, SpacesVocab.PUBKEY_HASH, ADMIN_KEY, SPACES);
        c.add(pa, SpacesVocab.VIA_NANOPUB, np, SPACES);
        c.add(pa, DCTERMS.CREATED, date("2026-06-01T00:00:00Z"), SPACES);
        c.add(np, npa("hasLoadNumber"), vf.createLiteral(1L), NPA.GRAPH);
        c.prepareUpdate(QueryLanguage.SPARQL, AuthorityResolver.presetAttachmentValidationUpdate(STATE, -1)).execute();
    }

    private Set<String> attachedRoles() {
        Set<String> roles = new TreeSet<>();
        try (var result = c.prepareTupleQuery(QueryLanguage.SPARQL, """
                PREFIX npa: <%1$s>
                PREFIX gen: <%2$s>
                SELECT ?role WHERE { GRAPH <%3$s> {
                  ?ra a gen:RoleAssignment ; npa:forSpaceRef <%4$s> ; gen:hasRole ?role .
                } }
                """.formatted(NPA.NAMESPACE, GEN.NAMESPACE, STATE, REF)).evaluate()) {
            while (result.hasNext()) {
                roles.add(result.next().getValue("role").stringValue());
            }
        }
        return roles;
    }

    private static Literal date(String iso) {
        try {
            return vf.createLiteral(DatatypeFactory.newInstance().newXMLGregorianCalendar(iso));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
