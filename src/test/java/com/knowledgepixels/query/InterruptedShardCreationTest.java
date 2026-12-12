package com.knowledgepixels.query;

import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
import org.eclipse.rdf4j.query.QueryLanguage;
import org.eclipse.rdf4j.query.TupleQuery;
import org.eclipse.rdf4j.query.TupleQueryResult;
import org.eclipse.rdf4j.repository.RepositoryConnection;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.nanopub.NanopubUtils;
import org.nanopub.vocabulary.NPA;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Issue #206: creating a shard repo and writing its initial triples are two requests. If
 * the second one fails, the repo exists but is empty, and the empty-chain guard in
 * {@code fetchRepoStatus} used to refuse it forever, stalling the loader. A retry now
 * completes the creation, but only if the repo is really empty: a repo with content and
 * no chain has lost data and must still be refused.
 */
class InterruptedShardCreationTest {

    private static final ValueFactory VF = SimpleValueFactory.getInstance();

    private static final IRI NP_ID = VF.createIRI("https://w3id.org/np/RA" + "B".repeat(43));
    private static final IRI TYPE = VF.createIRI("https://example.org/SomeType");
    private static final List<Statement> CONTENT = List.of(
            VF.createStatement(VF.createIRI("https://example.org/s"), VF.createIRI("https://example.org/p"),
                    VF.createLiteral("o"), VF.createIRI(NP_ID + "/assertion")));

    private static String typeRepo() {
        return "type_" + Utils.createHash(TYPE);
    }

    private static void initIfEmpty(InMemoryTripleStore store, String repoName) {
        try (RepositoryConnection conn = store.connection(repoName)) {
            conn.begin();
            TripleStore.initShardRepoIfEmpty(conn, repoName);
            conn.commit();
        }
    }

    private static String thisRepo(IRI predicate, String object) {
        return "ASK { graph <" + NPA.GRAPH + "> { <" + NPA.THIS_REPO + "> <" + predicate + "> " + object + " } }";
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void loadCompletesTheCreationOfAnEmptyShard() {
        try (InMemoryTripleStore store = new InMemoryTripleStore()) {
            String repoName = typeRepo();

            NanopubLoader.loadNanopubToRepo(NP_ID, CONTENT, repoName);

            try (RepositoryConnection conn = store.connection(repoName)) {
                NanopubLoader.RepoStatus status = NanopubLoader.fetchRepoStatus(conn, NP_ID, repoName);
                assertTrue(status.isLoaded());
                assertEquals(1L, status.count());
                assertEquals(NanopubUtils.updateXorChecksum(NP_ID, NanopubUtils.INIT_CHECKSUM), status.checksum());
                assertTrue(conn.hasStatement(CONTENT.getFirst(), false));
            }
            assertTrue(store.ask(repoName, thisRepo(NPA.HAS_REPO_INIT_ID, "?id")));
            assertTrue(store.ask(repoName, thisRepo(NPA.HAS_COVERAGE_ITEM, "<" + TYPE + ">")));
            assertTrue(store.ask(repoName, thisRepo(NPA.HAS_COVERAGE_FILTER, "\"_" + repoName + "\"")));
        }
    }

    @Test
    void shardWithContentButNoChainIsLeftAlone() {
        try (InMemoryTripleStore store = new InMemoryTripleStore()) {
            String repoName = typeRepo();
            try (RepositoryConnection conn = store.connection(repoName)) {
                conn.add(CONTENT);
            }

            initIfEmpty(store, repoName);

            assertEquals(0L, store.graphSize(repoName, NPA.GRAPH));
        }
    }

    @Test
    void initializedShardIsLeftAlone() {
        try (InMemoryTripleStore store = new InMemoryTripleStore()) {
            String repoName = typeRepo();
            initIfEmpty(store, repoName);
            long size = store.graphSize(repoName, NPA.GRAPH);
            assertEquals(6L, size);

            initIfEmpty(store, repoName);

            assertEquals(size, store.graphSize(repoName, NPA.GRAPH));
        }
    }

    @Test
    void emptyCoreRepoIsLeftAlone() {
        try (InMemoryTripleStore store = new InMemoryTripleStore()) {
            for (String repoName : List.of("full", "meta", "text")) {
                initIfEmpty(store, repoName);
                assertEquals(0L, store.graphSize(repoName, NPA.GRAPH), repoName);
            }
        }
    }

    /** A store that answers with no rows at all (issue #142) has not shown that it is empty. */
    @Test
    void missingCountRowIsNotTakenAsEmpty() {
        TupleQueryResult noRows = mock(TupleQueryResult.class);
        TupleQuery query = mock(TupleQuery.class);
        when(query.evaluate()).thenReturn(noRows);
        RepositoryConnection conn = mock(RepositoryConnection.class);
        when(conn.prepareTupleQuery(any(QueryLanguage.class), anyString())).thenReturn(query);

        TripleStore.initShardRepoIfEmpty(conn, "type_" + "0".repeat(64));

        verify(conn, never()).add(any(IRI.class), any(IRI.class), any(), any(IRI.class));
    }
}
