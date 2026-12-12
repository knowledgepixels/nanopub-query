package com.knowledgepixels.query;

import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
import org.eclipse.rdf4j.repository.RepositoryConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nanopub.Nanopub;
import org.nanopub.NanopubImpl;
import org.nanopub.NanopubUtils;
import org.nanopub.extra.security.SignatureUtils;
import org.nanopub.testsuite.NanopubTestSuite;
import org.nanopub.testsuite.TestSuiteEntry;
import org.nanopub.testsuite.TestSuiteSubfolder;
import org.nanopub.vocabulary.NPA;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Issue #192: {@code full} can lose commits the backend had acknowledged, while
 * {@code meta} and the pubkey repos keep them. The sweep over {@code full} can't see
 * these holes; {@link ShardReconciler#runFullRepoTick()} finds and fills them.
 *
 * <p>The tests produce that state the way it arises: load everything, then roll
 * {@code full} back to what it held earlier.
 */
class FullRepoHoleRepairTest {

    private static final ValueFactory VF = SimpleValueFactory.getInstance();

    private static final List<Nanopub> NANOPUBS = new ArrayList<>();

    private InMemoryTripleStore store;
    private long repairedBefore;

    @BeforeAll
    static void readSignedNanopubs() throws Exception {
        for (TestSuiteEntry entry : NanopubTestSuite.getLatest().getValid(TestSuiteSubfolder.SIGNED)) {
            Nanopub np = new NanopubImpl(entry.toFile());
            boolean isNew = NANOPUBS.stream().noneMatch(other -> other.getUri().equals(np.getUri()));
            if (isNew && np.getUri().stringValue().matches(".*RA[A-Za-z0-9_-]{43}") && NANOPUBS.size() < 4) {
                NANOPUBS.add(np);
            }
        }
        assertEquals(4, NANOPUBS.size());
    }

    @BeforeEach
    void openStore() {
        ShardReconciler.unrepairableGap = 0;
        repairedBefore = ShardReconciler.repairedShardCount;
        store = new InMemoryTripleStore();
        for (String repoName : List.of("full", "meta")) {
            setChain(repoName, 0, NanopubUtils.INIT_CHECKSUM);
        }
    }

    @AfterEach
    void closeStore() {
        store.close();
        ShardReconciler.unrepairableGap = 0;
    }

    private void setChain(String repoName, long count, String checksum) {
        try (RepositoryConnection conn = store.connection(repoName)) {
            conn.remove(NPA.THIS_REPO, NPA.HAS_NANOPUB_COUNT, null, NPA.GRAPH);
            conn.remove(NPA.THIS_REPO, NPA.HAS_NANOPUB_CHECKSUM, null, NPA.GRAPH);
            conn.add(NPA.THIS_REPO, NPA.HAS_NANOPUB_COUNT, VF.createLiteral(count), NPA.GRAPH);
            conn.add(NPA.THIS_REPO, NPA.HAS_NANOPUB_CHECKSUM, VF.createLiteral(checksum), NPA.GRAPH);
        }
    }

    private List<Statement> snapshot(String repoName) {
        try (RepositoryConnection conn = store.connection(repoName);
             var statements = conn.getStatements(null, null, null, false)) {
            return statements.stream().toList();
        }
    }

    private void restore(String repoName, List<Statement> snapshot) {
        try (RepositoryConnection conn = store.connection(repoName)) {
            conn.clear();
            conn.add(snapshot);
        }
    }

    private static String pubkeyRepo(Nanopub np) throws Exception {
        return "pubkey_" + Utils.createHash(SignatureUtils.getSignatureElement(np).getPublicKeyString());
    }

    /** Loads all nanopubs, then rolls {@code full} back to the first {@code kept} ones. */
    private void loadAllThenRollBackFullTo(int kept) throws Exception {
        List<Statement> earlier = kept == 0 ? snapshot("full") : null;
        for (int i = 0; i < NANOPUBS.size(); i++) {
            assertTrue(NanopubLoader.loadToFullRepo(NANOPUBS.get(i)));
            if (i + 1 == kept) {
                earlier = snapshot("full");
            }
        }
        List<Statement> complete = snapshot("full");
        restore("meta", complete);
        for (Nanopub np : NANOPUBS) {
            restore(pubkeyRepo(np), complete);
        }
        restore("full", earlier);
        assertEquals(kept, status("full", NANOPUBS.getFirst().getUri()).count());
    }

    private NanopubLoader.RepoStatus status(String repoName, IRI npId) {
        try (RepositoryConnection conn = store.connection(repoName)) {
            return NanopubLoader.fetchRepoStatus(conn, npId, repoName);
        }
    }

    private boolean inFull(Nanopub np) {
        return status("full", np.getUri()).isLoaded();
    }

    private long repaired() {
        return ShardReconciler.repairedShardCount - repairedBefore;
    }

    @Test
    void lostNanopubsAreRestoredWithTheirContent() throws Exception {
        loadAllThenRollBackFullTo(1);

        ShardReconciler.runFullRepoTick();

        assertEquals(3, repaired());
        for (Nanopub np : NANOPUBS) {
            assertTrue(inFull(np), np.getUri().stringValue());
            try (RepositoryConnection conn = store.connection("full")) {
                for (Statement st : NanopubUtils.getStatements(np)) {
                    assertTrue(conn.hasStatement(st, false, st.getContext()));
                }
            }
        }
        // Order-independent checksum: equal to meta's although the load order differs.
        IRI any = NANOPUBS.getFirst().getUri();
        assertEquals(status("meta", any).count(), status("full", any).count());
        assertEquals(status("meta", any).checksum(), status("full", any).checksum());
    }

    @Test
    void holeInTheMiddleIsFound() throws Exception {
        loadAllThenRollBackFullTo(1);
        NanopubLoader.loadToFullRepo(NANOPUBS.get(3));

        ShardReconciler.runFullRepoTick();

        assertEquals(2, repaired());
        assertEquals(status("meta", NANOPUBS.getFirst().getUri()).checksum(),
                status("full", NANOPUBS.getFirst().getUri()).checksum());
    }

    @Test
    void nothingIsWrittenWhenFullIsCompleteOrAhead() throws Exception {
        loadAllThenRollBackFullTo(4);
        List<Statement> before = snapshot("full");
        ShardReconciler.runFullRepoTick();
        assertEquals(before.size(), snapshot("full").size());

        // A load in flight: already in full, not in meta yet.
        setChain("meta", 3, NanopubUtils.INIT_CHECKSUM);
        ShardReconciler.runFullRepoTick();
        assertEquals(before.size(), snapshot("full").size());
        assertEquals(0, repaired());
    }

    @Test
    void nanopubWithoutLocalContentIsSkippedAndDoesNotBlockOthers() throws Exception {
        loadAllThenRollBackFullTo(1);
        Nanopub gone = NANOPUBS.get(3);
        try (RepositoryConnection conn = store.connection(pubkeyRepo(gone))) {
            conn.remove(gone.getUri(), null, null);
        }

        ShardReconciler.runFullRepoTick();
        assertEquals(2, repaired());
        assertFalse(inFull(gone));
        assertTrue(inFull(NANOPUBS.get(1)));
        assertTrue(inFull(NANOPUBS.get(2)));

        // Nothing left to gain from it: remembered, so later ticks don't search again.
        ShardReconciler.runFullRepoTick();
        assertEquals(1, ShardReconciler.unrepairableGap);
        assertEquals(2, repaired());
    }

    @Test
    void wrongCountIsRememberedButNewLossesAreStillFound() throws Exception {
        loadAllThenRollBackFullTo(4);
        List<Statement> complete = snapshot("full");
        String checksum = status("full", NANOPUBS.getFirst().getUri()).checksum();
        setChain("full", 2, checksum);

        ShardReconciler.runFullRepoTick();
        assertEquals(0, repaired());
        assertEquals(2, ShardReconciler.unrepairableGap);

        Nanopub lost = NANOPUBS.get(2);
        List<Statement> withoutLost = complete.stream()
                .filter(st -> !st.getSubject().equals(lost.getUri())).toList();
        restore("full", withoutLost);
        setChain("full", 1, checksum);

        ShardReconciler.runFullRepoTick();
        assertEquals(1, repaired());
        assertTrue(inFull(lost));
    }
}
