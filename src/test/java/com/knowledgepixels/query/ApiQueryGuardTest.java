package com.knowledgepixels.query;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ApiQueryGuardTest {

    private static final String Q = "RAhmf1qdhKBoZD8WkzWSyXre5v6qqPHsdkYYlwbmLDdSc/get-recently-active-spaces?";

    // At most 2 identical requests at once; a failure after 5 s blocks until start + 60 s.
    private final ApiQueryGuard guard = new ApiQueryGuard(2, 5_000, 60_000, 120_000);

    private ApiQueryGuard.Admitted admit(String key, long now) {
        ApiQueryGuard.Admission a = guard.admit(key, now);
        return assertInstanceOf(ApiQueryGuard.Admitted.class, a);
    }

    private ApiQueryGuard.Refused refuse(String key, long now) {
        ApiQueryGuard.Admission a = guard.admit(key, now);
        return assertInstanceOf(ApiQueryGuard.Refused.class, a);
    }

    @Test
    void capsIdenticalRequestsInFlight() {
        admit(Q, 0);
        admit(Q, 100);
        ApiQueryGuard.Refused r = refuse(Q, 200);
        assertTrue(r.reason().contains("2 identical requests"));
        assertEquals(5, r.retryAfterSeconds());
        // Other parameters, or another query, are separate.
        admit(Q + "space=x", 200);
        admit("RAother/q?", 200);
    }

    @Test
    void completedRequestFreesItsSlot() {
        ApiQueryGuard.Admitted a = admit(Q, 0);
        admit(Q, 0);
        refuse(Q, 1_000);
        guard.release(a, true, 1_000);
        admit(Q, 1_000);
    }

    @Test
    void slowFailureBlocksUntilTheEvaluationMustHaveStopped() {
        ApiQueryGuard.Admitted a = admit(Q, 0);
        // The edge gave up after 10 s; RDF4J may run on until 60 s.
        guard.release(a, false, 10_000);
        ApiQueryGuard.Refused r = refuse(Q, 10_000);
        assertEquals(50, r.retryAfterSeconds());
        assertEquals(1, refuse(Q, 59_001).retryAfterSeconds());
        admit(Q, 60_000);
        // Unrelated requests are unaffected meanwhile.
        admit(Q + "space=x", 20_000);
    }

    @Test
    void quickFailureDoesNotBlock() {
        // E.g. a client cancelling the slower instances once one has answered.
        ApiQueryGuard.Admitted a = admit(Q, 0);
        guard.release(a, false, 1_200);
        admit(Q, 1_300);
    }

    @Test
    void slowSuccessDoesNotBlock() {
        ApiQueryGuard.Admitted a = admit(Q, 0);
        guard.release(a, true, 30_000);
        admit(Q, 30_000);
    }

    @Test
    void blockFromAnEarlierStartIsNotShortenedByALaterOne() {
        ApiQueryGuard.Admitted first = admit(Q, 0);
        ApiQueryGuard.Admitted second = admit(Q, 3_000);
        guard.release(second, false, 9_000);   // blocks until 63 s
        guard.release(first, false, 10_000);   // would block until 60 s only
        assertEquals(53, refuse(Q, 10_000).retryAfterSeconds());
    }

    @Test
    void unreleasedRequestsStopCountingWhenStale() {
        admit(Q, 0);
        admit(Q, 0);
        refuse(Q, 119_999);
        admit(Q, 120_000);
    }

    @Test
    void secondReleaseIsIgnoredAndPurgeDropsIdleKeys() {
        ApiQueryGuard.Admitted a = admit(Q, 0);
        guard.release(a, true, 100);
        guard.release(a, false, 10_000);
        admit(Q, 10_000);
        assertEquals(1, guard.trackedKeys());

        ApiQueryGuard.Admitted b = admit(Q + "space=x", 0);
        guard.release(b, false, 10_000);
        guard.purge(30_000);
        assertEquals(2, guard.trackedKeys());   // one in flight, one blocked
        guard.purge(240_000);                   // in-flight request stale, block over
        assertEquals(0, guard.trackedKeys());
    }

    @Test
    void zeroDisablesEachRule() {
        ApiQueryGuard open = new ApiQueryGuard(0, 0, 60_000, 120_000);
        ApiQueryGuard.Admitted a = null;
        for (int i = 0; i < 20; i++) {
            a = assertInstanceOf(ApiQueryGuard.Admitted.class, open.admit(Q, 0));
        }
        open.release(a, false, 30_000);
        assertInstanceOf(ApiQueryGuard.Admitted.class, open.admit(Q, 30_000));
    }

    @Test
    void fromEnvironmentUsesTheRdf4jLimit() {
        ApiQueryGuard g = ApiQueryGuard.fromEnvironment(60);
        ApiQueryGuard.Admitted a = assertInstanceOf(ApiQueryGuard.Admitted.class, g.admit(Q, 0));
        g.release(a, false, 10_000);
        ApiQueryGuard.Refused r = assertInstanceOf(ApiQueryGuard.Refused.class, g.admit(Q, 10_000));
        assertEquals(50, r.retryAfterSeconds());
        // Without an RDF4J limit, 60 s is assumed.
        ApiQueryGuard g0 = ApiQueryGuard.fromEnvironment(0);
        a = assertInstanceOf(ApiQueryGuard.Admitted.class, g0.admit(Q, 0));
        g0.release(a, false, 10_000);
        assertEquals(50, assertInstanceOf(ApiQueryGuard.Refused.class, g0.admit(Q, 10_000)).retryAfterSeconds());
    }

    // The wider limits, as on 2026-12-22: one query, many different parameter values.

    private static final String PV = "RAsdgRZ1Mj7fkgUH8WJbf5tlLakWkl8BMQtR0ISFS9LtE/list-part-view-displays";

    // At most 3 evaluations per query and 5 per repository; identical requests as above.
    private final ApiQueryGuard wide = new ApiQueryGuard(2, 3, 5, 5_000, 60_000, 120_000);

    private ApiQueryGuard.Admitted admitWide(String query, String params, String repo, long now) {
        return assertInstanceOf(ApiQueryGuard.Admitted.class, wide.admit(query + "?" + params, query, repo, now));
    }

    private ApiQueryGuard.Refused refuseWide(String query, String params, String repo, long now) {
        return assertInstanceOf(ApiQueryGuard.Refused.class, wide.admit(query + "?" + params, query, repo, now));
    }

    @Test
    void capsRequestsInFlightPerQuery() {
        admitWide(PV, "partid=a", "full", 0);
        admitWide(PV, "partid=b", "full", 0);
        ApiQueryGuard.Admitted c = admitWide(PV, "partid=c", "full", 0);
        ApiQueryGuard.Refused r = refuseWide(PV, "partid=d", "full", 100);
        assertTrue(r.reason().contains("3 requests for this query"));
        assertEquals(5, r.retryAfterSeconds());
        // Another query on the same repository is not affected.
        admitWide("RAother/q", "", "full", 100);
        // A request that completes frees its place at once.
        wide.release(c, true, 2_000);
        admitWide(PV, "partid=d", "full", 2_000);
    }

    @Test
    void slowFailuresCountPerQueryUntilRdf4jMustHaveStopped() {
        ApiQueryGuard.Admitted a = admitWide(PV, "partid=a", "full", 0);
        ApiQueryGuard.Admitted b = admitWide(PV, "partid=b", "full", 1_000);
        ApiQueryGuard.Admitted c = admitWide(PV, "partid=c", "full", 2_000);
        // The edge gives up on all three after 10 s; RDF4J goes on evaluating them.
        wide.release(a, false, 10_000);
        wide.release(b, false, 11_000);
        wide.release(c, false, 12_000);
        ApiQueryGuard.Refused r = refuseWide(PV, "partid=d", "full", 12_000);
        assertTrue(r.reason().contains("3 requests for this query"));
        assertEquals(5, r.retryAfterSeconds());
        // Close to the end of the first evaluation, the wait is what is left of it.
        assertEquals(2, refuseWide(PV, "partid=d", "full", 58_500).retryAfterSeconds());
        // At start + 60 s the first one has stopped, and one more may run.
        admitWide(PV, "partid=d", "full", 60_000);
        refuseWide(PV, "partid=e", "full", 60_500);
    }

    @Test
    void quickFailuresAndCompletedRequestsDoNotCountPerQuery() {
        for (int i = 0; i < 10; i++) {
            ApiQueryGuard.Admitted a = admitWide(PV, "partid=" + i, "full", i * 100);
            // A racing client cancels after 2 s, or the query completes after 8 s.
            wide.release(a, i % 2 == 0, i * 100 + (i % 2 == 0 ? 8_000 : 2_000));
        }
        admitWide(PV, "partid=x", "full", 9_000);
    }

    @Test
    void capsEvaluationsPerRepository() {
        ApiQueryGuard.Admitted first = null;
        for (int i = 0; i < 5; i++) {
            ApiQueryGuard.Admitted a = admitWide("RAquery" + i + "/q", "", "full", 0);
            if (first == null) {
                first = a;
            }
        }
        ApiQueryGuard.Refused r = refuseWide("RAquery5/q", "", "full", 100);
        assertTrue(r.reason().contains("5 requests on the repository full"));
        // Other repositories have their own count.
        admitWide("RAquery5/q", "", "meta", 100);
        // A slow failure keeps its place on the repository, too.
        wide.release(first, false, 10_000);
        refuseWide("RAquery5/q", "", "full", 10_000);
        admitWide("RAquery5/q", "", "full", 60_000);
    }

    @Test
    void identicalRulesStillComeFirst() {
        admitWide(PV, "partid=a", "full", 0);
        admitWide(PV, "partid=a", "full", 0);
        ApiQueryGuard.Refused r = refuseWide(PV, "partid=a", "full", 100);
        assertTrue(r.reason().contains("2 identical requests"));
        // The refused request took no place: one more with other parameters may run.
        admitWide(PV, "partid=b", "full", 100);
        refuseWide(PV, "partid=c", "full", 100);
    }

    @Test
    void unreleasedRequestsStopCountingPerQueryAndRepository() {
        admitWide(PV, "partid=a", "full", 0);
        admitWide(PV, "partid=b", "full", 0);
        ApiQueryGuard.Admitted c = admitWide(PV, "partid=c", "full", 0);
        refuseWide(PV, "partid=d", "full", 119_999);
        admitWide(PV, "partid=d", "full", 120_000);
        // A late release of a request that stopped counting changes nothing.
        wide.release(c, false, 121_000);
        admitWide(PV, "partid=e", "full", 121_000);
        admitWide(PV, "partid=f", "full", 121_000);
        refuseWide(PV, "partid=g", "full", 121_000);
    }

    @Test
    void purgeDropsIdleQueriesAndRepositories() {
        ApiQueryGuard.Admitted a = admitWide(PV, "partid=a", "full", 0);
        ApiQueryGuard.Admitted b = admitWide("RAother/q", "", "meta", 0);
        assertEquals(4, wide.trackedGroups());
        wide.release(a, false, 10_000);
        wide.release(b, true, 10_000);
        wide.purge(30_000);
        assertEquals(2, wide.trackedGroups());   // PV and full: RDF4J may still be evaluating
        wide.purge(60_000);
        assertEquals(0, wide.trackedGroups());
    }

    @Test
    void withoutQueryAndRepoOnlyTheIdenticalRulesApply() {
        for (int i = 0; i < 20; i++) {
            assertInstanceOf(ApiQueryGuard.Admitted.class, wide.admit(PV + "?partid=" + i, 0));
        }
        assertEquals(0, wide.trackedGroups());
    }

    @Test
    void fromEnvironmentCapsQueriesAndRepositories() {
        ApiQueryGuard g = ApiQueryGuard.fromEnvironment(60);
        for (int i = 0; i < 16; i++) {
            assertInstanceOf(ApiQueryGuard.Admitted.class, g.admit(PV + "?partid=" + i, PV, "full", 0));
        }
        assertInstanceOf(ApiQueryGuard.Refused.class, g.admit(PV + "?partid=x", PV, "full", 0));
        for (int i = 0; i < 48; i++) {
            assertInstanceOf(ApiQueryGuard.Admitted.class, g.admit("RAq" + i + "/q?", "RAq" + i + "/q", "full", 0));
        }
        ApiQueryGuard.Refused r = assertInstanceOf(ApiQueryGuard.Refused.class, g.admit("RAq48/q?", "RAq48/q", "full", 0));
        assertTrue(r.reason().contains("64 requests on the repository full"));
    }

}
