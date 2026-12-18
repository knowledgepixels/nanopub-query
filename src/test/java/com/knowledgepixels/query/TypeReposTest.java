package com.knowledgepixels.query;

import com.google.common.util.concurrent.MoreExecutors;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
import org.eclipse.rdf4j.model.vocabulary.DCTERMS;
import org.eclipse.rdf4j.model.vocabulary.PROV;
import org.eclipse.rdf4j.model.vocabulary.RDFS;
import org.eclipse.rdf4j.repository.RepositoryConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nanopub.Nanopub;
import org.nanopub.NanopubCreator;
import org.nanopub.NanopubUtils;
import org.nanopub.extra.security.SignNanopub;
import org.nanopub.extra.security.SignatureAlgorithm;
import org.nanopub.extra.security.SignatureUtils;
import org.nanopub.extra.security.TransformContext;
import org.nanopub.vocabulary.NPA;
import org.nanopub.vocabulary.NPX;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Issue #275: new type repos are created at a bounded rate. A type that has to wait is
 * skipped by the loader, and its repo is filled in later with everything it missed.
 *
 * <p>These tests run complete loads of freshly signed nanopubs against the in-memory
 * store, with the per-repo writes on the test thread.
 */
class TypeReposTest {

    private static final ValueFactory VF = SimpleValueFactory.getInstance();
    private static final long INTERVAL = 30_000;

    private static final IRI TYPE_A = VF.createIRI("https://example.org/types/A");
    private static final IRI TYPE_B = VF.createIRI("https://example.org/types/B");
    private static final IRI TYPE_C = VF.createIRI("https://example.org/types/C");
    private static final IRI TYPE_D = VF.createIRI("https://example.org/types/D");

    private static KeyPair alice, bob;
    private static int serial = 0;

    private InMemoryTripleStore store;
    private ExecutorService realPool;
    private final AtomicLong now = new AtomicLong(1_000_000);

    @BeforeAll
    static void makeKeys() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        alice = generator.generateKeyPair();
        bob = generator.generateKeyPair();
    }

    @BeforeEach
    void setUp() {
        store = new InMemoryTripleStore();
        // No type repo exists at startup, whatever the tests seed or look into.
        store.setRepositoryNames(Set.of());
        realPool = NanopubLoader.setLoadingPoolForTesting(MoreExecutors.newDirectExecutorService());
        TypeRepos.resetForTesting();
        TypeRepos.clock = now::get;
        TypeRepos.pacingOverride = true;
        TypeRepos.burstOverride = 1;
        TypeRepos.intervalMillisOverride = INTERVAL;
        // Each repo starts with the count and checksum that the loader adds to.
        for (String repoName : List.of("meta", "full", "text", "last30d", "spaces", pubkeyRepo(alice), pubkeyRepo(bob),
                repo(TYPE_A), repo(TYPE_B), repo(TYPE_C), repo(TYPE_D))) {
            try (RepositoryConnection conn = store.connection(repoName)) {
                conn.add(NPA.THIS_REPO, NPA.HAS_NANOPUB_COUNT, VF.createLiteral(0L), NPA.GRAPH);
                conn.add(NPA.THIS_REPO, NPA.HAS_NANOPUB_CHECKSUM, VF.createLiteral(NanopubUtils.INIT_CHECKSUM), NPA.GRAPH);
            }
        }
    }

    @AfterEach
    void tearDown() {
        TypeRepos.resetForTesting();
        NanopubLoader.setLoadingPoolForTesting(realPool);
        store.close();
    }

    private static String repo(IRI typeIri) {
        return TypeRepos.repoName(typeIri);
    }

    private static String pubkeyRepo(KeyPair key) {
        return "pubkey_" + Utils.createHash(SignatureUtils.encodePublicKey(key.getPublic()));
    }

    /** A signed nanopub of the given types; with {@code retracts}, a retraction of that nanopub. */
    private static Nanopub sign(KeyPair key, IRI retracts, IRI... types) throws Exception {
        IRI signer = VF.createIRI("https://example.org/people/" + (key == alice ? "alice" : "bob"));
        NanopubCreator creator = new NanopubCreator(true);
        // Two predicates per assertion: the only predicate of an assertion would count as a type too.
        IRI thing = VF.createIRI("https://example.org/thing/" + (++serial));
        creator.addAssertionStatement(thing, RDFS.LABEL, VF.createLiteral("thing " + serial));
        if (retracts == null) {
            creator.addAssertionStatement(thing, RDFS.COMMENT, VF.createLiteral("a thing"));
        } else {
            creator.addAssertionStatement(signer, NPX.RETRACTS, retracts);
        }
        creator.addProvenanceStatement(PROV.WAS_ATTRIBUTED_TO, signer);
        creator.addPubinfoStatement(DCTERMS.CREATOR, signer);
        for (IRI typeIri : types) {
            creator.addPubinfoStatement(NPX.HAS_NANOPUB_TYPE, typeIri);
        }
        return SignNanopub.signAndTransform(creator.finalizeNanopub(true),
                new TransformContext(SignatureAlgorithm.RSA, key, signer, false, false, false));
    }

    private boolean holds(String repoName, Nanopub np) {
        return store.ask(repoName, "ASK { graph <" + NPA.GRAPH + "> { <" + np.getUri() + "> <" + NPA.HAS_LOAD_NUMBER + "> ?n } "
                + "graph <" + np.getAssertionUri() + "> { ?s ?p ?o } }");
    }

    private boolean marked(IRI typeIri, String state) {
        return store.ask(TripleStore.ADMIN_REPO, "ASK { graph <" + NPA.GRAPH + "> { <" + typeIri + "> <" + TypeRepos.HAS_TYPE_REPO_STATE + "> \"" + state + "\" } }");
    }

    private boolean marked(IRI typeIri) {
        return store.ask(TripleStore.ADMIN_REPO, "ASK { graph <" + NPA.GRAPH + "> { <" + typeIri + "> ?p ?o "
                + "filter(?p in (<" + TypeRepos.HAS_TYPE_REPO_STATE + ">, <" + TypeRepos.HAS_TYPE_REPO_REQUESTER + ">)) } }");
    }

    private void tickAfterOneInterval() {
        now.addAndGet(INTERVAL);
        TypeRepos.tick();
    }

    @Test
    void aTypeBeyondTheAllowanceWaitsAndLosesNothing() throws Exception {
        Nanopub a = sign(alice, null, TYPE_A);
        Nanopub b1 = sign(alice, null, TYPE_B);
        Nanopub b2 = sign(alice, null, TYPE_B);
        for (Nanopub np : List.of(a, b1, b2)) {
            NanopubLoader.load(np, -1);
        }

        assertTrue(holds(repo(TYPE_A), a), "the first new type is within the allowance");
        assertFalse(holds(repo(TYPE_B), b1));
        assertFalse(holds(repo(TYPE_B), b2));
        assertTrue(marked(TYPE_B, "pending"));
        for (Nanopub np : List.of(a, b1, b2)) {
            assertTrue(store.ask("meta", "ASK { graph <" + NPA.GRAPH + "> { <" + np.getUri() + "> <" + NPA.HAS_LOAD_NUMBER + "> ?n } }"),
                    "a waiting type doesn't keep the nanopub out of the other repos");
            assertTrue(holds("full", np));
            assertTrue(holds(pubkeyRepo(alice), np));
        }
        assertEquals(1, TypeRepos.waitingCount());

        TypeRepos.tick();
        assertFalse(holds(repo(TYPE_B), b1), "no allowance yet");

        tickAfterOneInterval();
        assertTrue(holds(repo(TYPE_B), b1));
        assertTrue(holds(repo(TYPE_B), b2));
        assertFalse(marked(TYPE_B), "markers are removed once the repo is complete");
        assertTrue(TypeRepos.isReady(TYPE_B));
        assertEquals(0, TypeRepos.waitingCount());
        assertEquals(2, store.count(repo(TYPE_B), "SELECT ?c WHERE { graph <" + NPA.GRAPH + "> { <" + NPA.THIS_REPO + "> <" + NPA.HAS_NANOPUB_COUNT + "> ?c } }"));

        Nanopub b3 = sign(alice, null, TYPE_B);
        NanopubLoader.load(b3, -1);
        assertTrue(holds(repo(TYPE_B), b3), "from then on the loader writes to the repo itself");
    }

    @Test
    void aRetractionLoadedWhileTheTypeWaitedReachesTheRepo() throws Exception {
        NanopubLoader.load(sign(alice, null, TYPE_A), -1);
        Nanopub target = sign(alice, null, TYPE_B);
        Nanopub retraction = sign(alice, target.getUri());
        NanopubLoader.load(target, -1);
        NanopubLoader.load(retraction, -1);
        assertFalse(holds(repo(TYPE_B), target));
        assertFalse(holds(repo(TYPE_B), retraction));

        tickAfterOneInterval();
        assertTrue(holds(repo(TYPE_B), target));
        assertTrue(holds(repo(TYPE_B), retraction), "a retraction is indexed under the types of what it retracts");
        assertTrue(store.ask(repo(TYPE_B), "ASK { graph <" + NPA.GRAPH + "> { <" + retraction.getUri() + "> <" + NPX.INVALIDATES + "> <" + target.getUri() + "> } }"));
    }

    @Test
    void aRetractionLoadedBeforeItsTargetReachesTheRepoToo() throws Exception {
        NanopubLoader.load(sign(alice, null, TYPE_A), -1);
        Nanopub target = sign(alice, null, TYPE_B);
        Nanopub retraction = sign(alice, target.getUri());
        NanopubLoader.load(retraction, -1);
        NanopubLoader.load(target, -1);

        tickAfterOneInterval();
        assertTrue(holds(repo(TYPE_B), target));
        assertTrue(holds(repo(TYPE_B), retraction));
    }

    @Test
    void waitingTypesSurviveARestart() throws Exception {
        NanopubLoader.load(sign(alice, null, TYPE_A), -1);
        Nanopub b = sign(alice, null, TYPE_B);
        NanopubLoader.load(b, -1);
        assertTrue(marked(TYPE_B, "pending"));

        // What a restart leaves: the store, and nothing in memory. rdf4j creates a repo on
        // first access, so one of the waiting type's name can exist by then.
        store.setRepositoryNames(Set.of(repo(TYPE_A), repo(TYPE_B)));
        TypeRepos.resetForTesting();
        TypeRepos.clock = now::get;
        TypeRepos.pacingOverride = true;
        TypeRepos.burstOverride = 0;
        TypeRepos.intervalMillisOverride = INTERVAL;

        Nanopub b2 = sign(alice, null, TYPE_B);
        NanopubLoader.load(b2, -1);
        assertFalse(holds(repo(TYPE_B), b2), "still waiting, although a repo of that name exists");
        assertEquals(1, TypeRepos.waitingCount());

        tickAfterOneInterval();
        assertTrue(holds(repo(TYPE_B), b));
        assertTrue(holds(repo(TYPE_B), b2));
    }

    @Test
    void aBuildThatWasInterruptedIsFinishedWithoutAllowance() throws Exception {
        NanopubLoader.load(sign(alice, null, TYPE_A), -1);
        Nanopub b = sign(alice, null, TYPE_B);
        NanopubLoader.load(b, -1);
        // As left by a restart between switching the type on and filling its repo.
        store.update(TripleStore.ADMIN_REPO, "DELETE { graph <" + NPA.GRAPH + "> { <" + TYPE_B + "> <" + TypeRepos.HAS_TYPE_REPO_STATE + "> ?s } } "
                + "INSERT { graph <" + NPA.GRAPH + "> { <" + TYPE_B + "> <" + TypeRepos.HAS_TYPE_REPO_STATE + "> \"building\" } } "
                + "WHERE { graph <" + NPA.GRAPH + "> { <" + TYPE_B + "> <" + TypeRepos.HAS_TYPE_REPO_STATE + "> ?s } }");
        TypeRepos.resetForTesting();
        TypeRepos.clock = now::get;
        TypeRepos.pacingOverride = true;
        TypeRepos.burstOverride = 0;
        TypeRepos.intervalMillisOverride = INTERVAL;

        assertFalse(TypeRepos.isReady(TYPE_B));
        Nanopub b2 = sign(alice, null, TYPE_B);
        NanopubLoader.load(b2, -1);
        assertTrue(holds(repo(TYPE_B), b2), "the loader already writes to a repo that is being filled");

        TypeRepos.tick();
        assertTrue(holds(repo(TYPE_B), b));
        assertTrue(TypeRepos.isReady(TYPE_B));
        assertFalse(marked(TYPE_B));
    }

    @Test
    void publishersTakeTurns() throws Exception {
        NanopubLoader.load(sign(alice, null, TYPE_A), -1);
        Nanopub aliceB = sign(alice, null, TYPE_B);
        Nanopub aliceC = sign(alice, null, TYPE_C);
        Nanopub bobD = sign(bob, null, TYPE_D);
        for (Nanopub np : List.of(aliceB, aliceC, bobD)) {
            NanopubLoader.load(np, -1);
        }
        assertEquals(3, TypeRepos.waitingCount());

        tickAfterOneInterval();
        assertTrue(holds(repo(TYPE_B), aliceB));
        assertFalse(holds(repo(TYPE_C), aliceC));
        assertFalse(holds(repo(TYPE_D), bobD));

        tickAfterOneInterval();
        assertTrue(holds(repo(TYPE_D), bobD), "bob's only type comes before alice's second one");
        assertFalse(holds(repo(TYPE_C), aliceC));

        tickAfterOneInterval();
        assertTrue(holds(repo(TYPE_C), aliceC));
    }

    @Test
    void aTypeWhoseRepoExistsNeverWaits() throws Exception {
        NanopubLoader.load(sign(alice, null, TYPE_A), -1);
        // Like every type repo from before this feature: it exists, and nothing is recorded about it.
        store.setRepositoryNames(Set.of(repo(TYPE_A), repo(TYPE_B)));
        TypeRepos.resetForTesting();
        TypeRepos.clock = now::get;
        TypeRepos.pacingOverride = true;
        TypeRepos.burstOverride = 0;
        TypeRepos.intervalMillisOverride = INTERVAL;

        Nanopub b = sign(alice, null, TYPE_B);
        NanopubLoader.load(b, -1);
        assertTrue(holds(repo(TYPE_B), b));
        assertEquals(0, TypeRepos.waitingCount());
    }

    @Test
    void noPacingBeforeTheInstanceServes() throws Exception {
        // Without the override the state decides, and a test instance is still launching.
        // The status is shared by all tests of a run, so another test class may have left it
        // at READY, depending on the order in which the classes run.
        StatusController.get().resetForTest();
        TypeRepos.pacingOverride = null;
        TypeRepos.burstOverride = 0;
        Nanopub a = sign(alice, null, TYPE_A);
        Nanopub b = sign(alice, null, TYPE_B);
        NanopubLoader.load(a, -1);
        NanopubLoader.load(b, -1);
        assertTrue(holds(repo(TYPE_A), a));
        assertTrue(holds(repo(TYPE_B), b));
        assertEquals(0, TypeRepos.waitingCount());
    }

    @Test
    void theReconcilerDoesNotExpectARepoThatIsWaiting() throws Exception {
        NanopubLoader.load(sign(alice, null, TYPE_A), -1);
        Nanopub b = sign(alice, null, TYPE_B);
        NanopubLoader.load(b, -1);
        String pubkeyHash = Utils.createHash(SignatureUtils.encodePublicKey(alice.getPublic()));

        Set<String> expected = ShardReconciler.expectedShardRepos(b.getUri(), pubkeyHash, Set.of(TYPE_A, TYPE_B), "full");
        assertTrue(expected.contains(repo(TYPE_A)));
        assertFalse(expected.contains(repo(TYPE_B)));

        tickAfterOneInterval();
        expected = ShardReconciler.expectedShardRepos(b.getUri(), pubkeyHash, Set.of(TYPE_A, TYPE_B), "full");
        assertTrue(expected.contains(repo(TYPE_B)));
    }

    @Test
    void aFailedBuildIsRetried() throws Exception {
        NanopubLoader.load(sign(alice, null, TYPE_A), -1);
        Nanopub b = sign(alice, null, TYPE_B);
        NanopubLoader.load(b, -1);
        // The source of the re-load is gone.
        List<org.eclipse.rdf4j.model.Statement> content;
        try (RepositoryConnection conn = store.connection(pubkeyRepo(alice)); var all = conn.getStatements(null, null, null, false)) {
            content = all.stream().toList();
            conn.clear();
        }

        tickAfterOneInterval();
        assertFalse(holds(repo(TYPE_B), b));
        assertTrue(marked(TYPE_B, "building"));
        assertFalse(TypeRepos.isReady(TYPE_B));

        try (RepositoryConnection conn = store.connection(pubkeyRepo(alice))) {
            conn.add(content);
        }
        TypeRepos.tick();
        assertTrue(holds(repo(TYPE_B), b), "the retry needs no new allowance");
        assertTrue(TypeRepos.isReady(TYPE_B));
    }

}
