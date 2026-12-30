package com.knowledgepixels.query;

import com.google.common.hash.Hashing;
import io.vertx.core.http.HttpServerResponse;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.ToIntFunction;

/**
 * Stops the queries that callers send as text from piling up evaluations in RDF4J, as
 * {@link ApiQueryGuard} does for the {@code /api} requests that name a published query.
 * These are the queries sent to a repository directly, under {@code /repo}, and those sent
 * to {@code /api} inside the request, as a query nanopublication that is not published.
 * <p>
 * The reason is the same: the public edge gives up on a request after 10 s, but RDF4J keeps
 * evaluating it until {@code RDF4J_QUERY_TIMEOUT_SECONDS}. A caller that sends queries which
 * do not finish in time, and sends the next one as soon as the edge has dropped the last,
 * has six times as many evaluations running as it has connections.
 * <p>
 * Such a query has no name that could be relied on, so the limits differ from those for
 * published queries. Three apply, each to the evaluations that are running <em>or may still be
 * running</em> in RDF4J: requests in flight, plus requests that ended without a complete
 * response after at least {@code slowFailureMillis}, until their start plus
 * {@code evaluationLimitMillis}:
 * <ul>
 *   <li><b>Identical requests</b> (same repository, same query text): the rules of
 *       {@link ApiQueryGuard}.</li>
 *   <li><b>All of them together</b>: at most {@code maxInFlight} (0 means no limit),
 *       whatever the repository. This is what keeps cores and readers for the {@code /api}
 *       requests.</li>
 *   <li><b>Their SERVICE clauses together</b>: at most {@code maxServiceClauses} (0 means
 *       no limit). Every SERVICE clause that runs on this instance holds one connection of
 *       the pool RDF4J has for such requests while it is evaluated, and the {@code /api}
 *       queries share that pool (see doc/deployment-rationale.md). A query that has more
 *       clauses than the limit by itself can never be admitted and is refused as a bad
 *       request.</li>
 * </ul>
 * RDF4J's own requests for the SERVICE clauses of a query arrive under {@code /repo} too.
 * They belong to an evaluation that has been counted already, or to an {@code /api} request,
 * and must not be passed to this guard.
 * <p>
 * Thread-safe. Requests that are never released (which should not happen) stop counting after
 * {@code staleAfterMillis}.
 */
class DirectQueryGuard {

    /**
     * Outcome of {@link #admit(String, String, int, long)}.
     */
    sealed interface Admission permits Admitted, Refused {
    }

    /**
     * The request may go ahead; pass this to {@link #release(Admitted, boolean, long)} when it ends.
     *
     * @param identical       the admission by the rules for identical requests
     * @param serviceClauses  how many SERVICE clauses the query has
     * @param startMillis     when the request was admitted
     */
    record Admitted(ApiQueryGuard.Admitted identical, int serviceClauses, long startMillis) implements Admission {
    }

    /**
     * The request is refused.
     *
     * @param status             the HTTP status to answer with: 400 for a query that is never
     *                           accepted, 503 for one that may be sent again later
     * @param reason             why, for the response body and the log
     * @param retryAfterSeconds  when to try again, for the {@code Retry-After} header; 0 for never
     */
    record Refused(int status, String reason, long retryAfterSeconds) implements Admission {
    }

    /**
     * What the evaluations that RDF4J is or may still be busy with add up to, by one measure.
     */
    private static final class Budget {
        private final ToIntFunction<Admitted> weight;
        private final List<Admitted> inFlight = new ArrayList<>();
        /** For each request that failed slowly: when RDF4J must have stopped evaluating it, and its weight. */
        private final List<long[]> evaluatingUntil = new ArrayList<>();

        Budget(ToIntFunction<Admitted> weight) {
            this.weight = weight;
        }

        int load(long now, long staleAfterMillis) {
            inFlight.removeIf(a -> now - a.startMillis() >= staleAfterMillis);
            evaluatingUntil.removeIf(e -> e[0] <= now);
            int load = 0;
            for (Admitted a : inFlight) {
                load += weight.applyAsInt(a);
            }
            for (long[] e : evaluatingUntil) {
                load += (int) e[1];
            }
            return load;
        }

        /** @return how long until the first slowly failed request stops counting, or -1 if there is none */
        long millisUntilFirstFree(long now) {
            long first = -1;
            for (long[] e : evaluatingUntil) {
                if (first < 0 || e[0] - now < first) {
                    first = e[0] - now;
                }
            }
            return first;
        }
    }

    private final ApiQueryGuard identicalRequests;
    private final int maxInFlight;
    private final int maxServiceClauses;
    private final long slowFailureMillis;
    private final long evaluationLimitMillis;
    private final long staleAfterMillis;
    private final Budget evaluations = new Budget(a -> 1);
    private final Budget serviceClauses = new Budget(Admitted::serviceClauses);

    /**
     * Creates a guard.
     *
     * @param maxIdenticalInFlight   how many identical requests may run at once; 0 for no limit
     * @param maxInFlight            how many evaluations RDF4J may be busy with; 0 for no limit
     * @param maxServiceClauses      how many SERVICE clauses these evaluations may have between
     *                               them; 0 for no limit
     * @param slowFailureMillis      how long a request must have run before its failure counts as
     *                               an evaluation that RDF4J is still busy with; 0 for never
     * @param evaluationLimitMillis  how long RDF4J may evaluate a query after it started
     * @param staleAfterMillis       after how long an unreleased request stops counting
     */
    DirectQueryGuard(int maxIdenticalInFlight, int maxInFlight, int maxServiceClauses, long slowFailureMillis,
                     long evaluationLimitMillis, long staleAfterMillis) {
        this.identicalRequests = new ApiQueryGuard(maxIdenticalInFlight, slowFailureMillis, evaluationLimitMillis,
                staleAfterMillis);
        this.maxInFlight = maxInFlight;
        this.maxServiceClauses = maxServiceClauses;
        this.slowFailureMillis = slowFailureMillis;
        this.evaluationLimitMillis = evaluationLimitMillis;
        this.staleAfterMillis = staleAfterMillis;
    }

    /**
     * Creates the guard configured by the environment: {@code NANOPUB_QUERY_MAX_DIRECT_IN_FLIGHT}
     * (default 16) and {@code NANOPUB_QUERY_MAX_DIRECT_SERVICE_CLAUSES} (default 40), and, shared
     * with {@link ApiQueryGuard}, {@code NANOPUB_QUERY_MAX_IDENTICAL_IN_FLIGHT} (default 3) and
     * {@code NANOPUB_QUERY_SLOW_FAILURE_SECONDS} (default 5), with the given RDF4J evaluation
     * limit. A non-positive limit means RDF4J has none, in which case 60 s is assumed.
     *
     * @param queryTimeoutSeconds the {@code RDF4J_QUERY_TIMEOUT_SECONDS} in force
     * @return the configured guard
     */
    static DirectQueryGuard fromEnvironment(int queryTimeoutSeconds) {
        long limitMillis = 1000L * (queryTimeoutSeconds > 0 ? queryTimeoutSeconds : 60);
        return new DirectQueryGuard(
                Utils.getEnvInt("NANOPUB_QUERY_MAX_IDENTICAL_IN_FLIGHT", 3),
                Utils.getEnvInt("NANOPUB_QUERY_MAX_DIRECT_IN_FLIGHT", 16),
                Utils.getEnvInt("NANOPUB_QUERY_MAX_DIRECT_SERVICE_CLAUSES", 40),
                1000L * Utils.getEnvInt("NANOPUB_QUERY_SLOW_FAILURE_SECONDS", 5),
                limitMillis,
                2 * limitMillis);
    }

    /**
     * Decides whether a query may go ahead.
     *
     * @param repo      the repository the query is sent to
     * @param query     the query text
     * @param clauses   how many SERVICE clauses the query has
     * @param now       the current time in milliseconds
     * @return {@link Admitted} or {@link Refused}
     */
    synchronized Admission admit(String repo, String query, int clauses, long now) {
        if (maxServiceClauses > 0 && clauses > maxServiceClauses) {
            return tooManyServiceClauses(clauses);
        }
        int running = evaluations.load(now, staleAfterMillis);
        if (maxInFlight > 0 && running >= maxInFlight) {
            return new Refused(503, "the database is or may still be evaluating " + running
                    + (running == 1 ? " query that was" : " queries that were") + " sent as text",
                    retryAfter(evaluations, now));
        }
        if (maxServiceClauses > 0 && clauses > 0) {
            int held = serviceClauses.load(now, staleAfterMillis);
            if (held + clauses > maxServiceClauses) {
                return new Refused(503, "the queries that were sent as text and that the database"
                        + " is or may still be evaluating have " + held + " SERVICE clauses, this one has " + clauses
                        + ", and " + maxServiceClauses + " may run at a time", retryAfter(serviceClauses, now));
            }
        }
        String key = repo + " " + Hashing.sha256().hashString(query, StandardCharsets.UTF_8);
        ApiQueryGuard.Admission identical = identicalRequests.admit(key, now);
        if (identical instanceof ApiQueryGuard.Refused refused) {
            return new Refused(503, refused.reason(), refused.retryAfterSeconds());
        }
        Admitted admitted = new Admitted((ApiQueryGuard.Admitted) identical, clauses, now);
        evaluations.inFlight.add(admitted);
        if (clauses > 0) {
            serviceClauses.inFlight.add(admitted);
        }
        return admitted;
    }

    /**
     * The limit on the SERVICE clauses of one query, which holds for published queries too:
     * more of them than may run at a time can never be evaluated together.
     *
     * @param clauses how many SERVICE clauses a query has
     * @return the refusal if that is more than a query may have, or null
     */
    Refused tooManyServiceClauses(int clauses) {
        if (maxServiceClauses <= 0 || clauses <= maxServiceClauses) {
            return null;
        }
        return new Refused(400, "the query has " + clauses + " SERVICE clauses, and at most " + maxServiceClauses
                + " are accepted", 0);
    }

    /**
     * Releases an admitted query once its response has ended or its connection has closed,
     * whichever comes first. A closed connection counts as not completed: the caller
     * (typically the edge, after 10 s) gave up, and RDF4J may still be evaluating the query.
     *
     * @param response the response to the caller
     * @param admitted the admission of the query
     */
    void releaseWhenDone(HttpServerResponse response, Admitted admitted) {
        AtomicBoolean released = new AtomicBoolean(false);
        response.endHandler(v -> {
            if (released.compareAndSet(false, true)) {
                release(admitted, response.getStatusCode() < 500, System.currentTimeMillis());
            }
        });
        response.closeHandler(v -> {
            if (released.compareAndSet(false, true)) {
                release(admitted, false, System.currentTimeMillis());
            }
        });
    }

    /**
     * Records the end of an admitted request. Call it exactly once per {@link Admitted}; further
     * calls are ignored.
     *
     * @param admitted   what {@link #admit(String, String, int, long)} returned
     * @param completed  whether a complete response with a non-error status was sent
     * @param now        the current time in milliseconds
     */
    synchronized void release(Admitted admitted, boolean completed, long now) {
        identicalRequests.release(admitted.identical(), completed, now);
        serviceClauses.inFlight.remove(admitted);
        if (!evaluations.inFlight.remove(admitted)) {
            return;
        }
        long until = admitted.startMillis() + evaluationLimitMillis;
        if (!completed && slowFailureMillis > 0 && now - admitted.startMillis() >= slowFailureMillis && until > now) {
            evaluations.evaluatingUntil.add(new long[]{until, 1});
            if (admitted.serviceClauses() > 0) {
                serviceClauses.evaluatingUntil.add(new long[]{until, admitted.serviceClauses()});
            }
        }
    }

    /**
     * Drops what stopped counting.
     *
     * @param now the current time in milliseconds
     */
    synchronized void purge(long now) {
        identicalRequests.purge(now);
        evaluations.load(now, staleAfterMillis);
        serviceClauses.load(now, staleAfterMillis);
    }

    /**
     * @return how many evaluations RDF4J is or may still be busy with (for tests)
     */
    synchronized int evaluations(long now) {
        return evaluations.load(now, staleAfterMillis);
    }

    /**
     * @return how many SERVICE clauses these evaluations have between them (for tests)
     */
    synchronized int serviceClauses(long now) {
        return serviceClauses.load(now, staleAfterMillis);
    }

    private long retryAfter(Budget budget, long now) {
        long free = budget.millisUntilFirstFree(now);
        long millis = free > 0 ? Math.min(free, slowFailureMillis > 0 ? slowFailureMillis : free) : slowFailureMillis;
        return Math.max(1, (millis + 999) / 1000);
    }

}
