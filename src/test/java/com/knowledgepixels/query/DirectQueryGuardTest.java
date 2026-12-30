package com.knowledgepixels.query;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DirectQueryGuardTest {

    // At most 2 identical requests, 4 evaluations and 10 SERVICE clauses at once; a failure
    // after 5 s counts until start + 60 s.
    private final DirectQueryGuard guard = new DirectQueryGuard(2, 4, 10, 5_000, 60_000, 120_000);

    private int serial;

    /** A query text that no other call of this method returns. */
    private String query() {
        return "select * where { ?s ?p ?o } limit " + (++serial);
    }

    private DirectQueryGuard.Admitted admit(String repo, String query, int clauses, long now) {
        return assertInstanceOf(DirectQueryGuard.Admitted.class, guard.admit(repo, query, clauses, now));
    }

    private DirectQueryGuard.Refused refuse(String repo, String query, int clauses, long now) {
        return assertInstanceOf(DirectQueryGuard.Refused.class, guard.admit(repo, query, clauses, now));
    }

    // ---- all evaluations together ----

    @Test
    void capsTheEvaluationsWhateverTheRepository() {
        admit("full", query(), 0, 0);
        admit("meta", query(), 0, 0);
        admit("text", query(), 0, 0);
        DirectQueryGuard.Admitted last = admit("last30d", query(), 0, 0);

        DirectQueryGuard.Refused r = refuse("admin", query(), 0, 100);
        assertEquals(503, r.status());
        assertTrue(r.reason().contains("4 queries"), r.reason());
        assertEquals(5, r.retryAfterSeconds());

        guard.release(last, true, 200);
        admit("admin", query(), 0, 200);
    }

    @Test
    void slowFailureCountsUntilTheEvaluationMustHaveStopped() {
        for (int i = 0; i < 3; i++) {
            admit("full", query(), 0, 0);
        }
        DirectQueryGuard.Admitted abandoned = admit("full", query(), 0, 0);
        // The edge gave up after 10 s; RDF4J may run on until 60 s.
        guard.release(abandoned, false, 10_000);

        assertEquals(4, guard.evaluations(10_000));
        assertEquals(503, refuse("meta", query(), 0, 10_000).status());
        assertEquals(1, refuse("meta", query(), 0, 59_500).retryAfterSeconds());
        assertEquals(3, guard.evaluations(60_000));
        admit("meta", query(), 0, 60_000);
    }

    @Test
    void quickFailureAndCompletedRequestStopCountingAtOnce() {
        DirectQueryGuard.Admitted failedQuickly = admit("full", query(), 2, 0);
        DirectQueryGuard.Admitted completedLate = admit("full", query(), 3, 0);

        guard.release(failedQuickly, false, 1_000);
        guard.release(completedLate, true, 30_000);

        assertEquals(0, guard.evaluations(30_000));
        assertEquals(0, guard.serviceClauses(30_000));
    }

    @Test
    void releasingTwiceCountsOnce() {
        DirectQueryGuard.Admitted a = admit("full", query(), 2, 0);
        guard.release(a, false, 10_000);
        guard.release(a, false, 10_000);

        assertEquals(1, guard.evaluations(10_000));
        assertEquals(2, guard.serviceClauses(10_000));
    }

    @Test
    void requestThatIsNeverReleasedStopsCounting() {
        admit("full", query(), 3, 0);

        assertEquals(1, guard.evaluations(119_999));
        assertEquals(0, guard.evaluations(120_000));
        assertEquals(0, guard.serviceClauses(120_000));
    }

    // ---- SERVICE clauses ----

    @Test
    void capsTheServiceClausesOfAllEvaluationsTogether() {
        admit("full", query(), 4, 0);
        DirectQueryGuard.Admitted second = admit("meta", query(), 5, 0);

        DirectQueryGuard.Refused r = refuse("full", query(), 2, 100);
        assertEquals(503, r.status());
        assertTrue(r.reason().contains("have 9 SERVICE clauses"), r.reason());
        // One that fits, and one without any, still go ahead.
        DirectQueryGuard.Admitted small = admit("full", query(), 1, 100);
        admit("full", query(), 0, 100);

        guard.release(second, true, 200);
        guard.release(small, true, 200);
        admit("full", query(), 6, 200);
        assertEquals(10, guard.serviceClauses(200));
    }

    @Test
    void slowFailureKeepsItsServiceClauses() {
        DirectQueryGuard.Admitted abandoned = admit("full", query(), 8, 0);
        guard.release(abandoned, false, 10_000);

        assertEquals(8, guard.serviceClauses(10_000));
        assertEquals(5, refuse("full", query(), 3, 10_000).retryAfterSeconds());
        admit("full", query(), 2, 10_000);
        admit("full", query(), 3, 60_000);
    }

    @Test
    void queryWithMoreClausesThanMayEverRunIsABadRequest() {
        DirectQueryGuard.Refused r = refuse("full", query(), 11, 0);

        assertEquals(400, r.status());
        assertTrue(r.reason().contains("11 SERVICE clauses"), r.reason());
        assertTrue(r.reason().contains("at most 10"), r.reason());
        assertEquals(0, guard.evaluations(0));
        // Exactly the limit is accepted.
        admit("full", query(), 10, 0);
    }

    // ---- identical requests ----

    @Test
    void capsIdenticalRequests() {
        String q = query();
        admit("full", q, 0, 0);
        admit("full", q, 0, 0);

        DirectQueryGuard.Refused r = refuse("full", q, 0, 100);
        assertEquals(503, r.status());
        assertTrue(r.reason().contains("2 identical requests"), r.reason());
        // The same text on another repository is another request.
        admit("meta", q, 0, 100);
        // A refused request is not counted.
        assertEquals(3, guard.evaluations(100));
    }

    @Test
    void identicalRequestIsRefusedWhileASlowFailureMayStillRun() {
        String q = query();
        DirectQueryGuard.Admitted a = admit("full", q, 0, 0);
        guard.release(a, false, 10_000);

        assertEquals(50, refuse("full", q, 0, 10_000).retryAfterSeconds());
        admit("full", q, 0, 60_000);
    }

    // ---- no limits ----

    @Test
    void zeroMeansNoLimit() {
        DirectQueryGuard unlimited = new DirectQueryGuard(0, 0, 0, 5_000, 60_000, 120_000);
        String q = query();
        for (int i = 0; i < 100; i++) {
            assertInstanceOf(DirectQueryGuard.Admitted.class, unlimited.admit("full", q, 50, i));
        }
    }

}
