package com.knowledgepixels.query;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Stops {@code /api} requests from piling up evaluations in RDF4J: copies of one request, many
 * requests for one query, or too many requests on one repository.
 * <p>
 * The public edge gives up on a request after 10 s, but RDF4J keeps evaluating it until
 * {@code RDF4J_QUERY_TIMEOUT_SECONDS} (60 s by default; see doc/deployment-rationale.md). A
 * client that retries a query which never finishes in time therefore starts a new 60-second
 * evaluation on every attempt while the earlier ones are still running. On 2026-11-05 one such
 * view query, requested a few times a minute, kept 6-9 copies running on every host and used
 * all their cores; the readers it kept open also stopped RDF4J from writing the {@code last30d}
 * repo to disk.
 * <p>
 * Requests are identical when they name the same query with the same parameters. Two rules
 * apply to them:
 * <ul>
 *   <li>At most {@code maxIdenticalInFlight} run at the same time (0 means no limit).</li>
 *   <li>When one ends without a complete response (an error status or a closed connection)
 *       after running for at least {@code slowFailureMillis}, RDF4J may still be evaluating it,
 *       so identical requests are refused until that evaluation must have stopped: its start
 *       plus {@code evaluationLimitMillis}. Quick failures do not count, so a client that cancels
 *       the slower hosts once one has answered does not block anything.</li>
 * </ul>
 * Identical requests are not the only way to pile up. On 2026-12-22 one query was requested
 * with about 400 different parameter values, each of which failed at the edge after 10 s and was
 * retried; RDF4J kept about 120 evaluations of it running on every host for hours, right at the
 * 128 concurrent readers its LMDB store allows per repository, and one host locked up there.
 * Two wider limits therefore count the evaluations that are running <em>or may still be
 * running</em> in RDF4J: requests in flight, plus requests that ended without a complete
 * response after at least {@code slowFailureMillis}, until their start plus
 * {@code evaluationLimitMillis}:
 * <ul>
 *   <li>at most {@code maxPerQuery} for one query, whatever its parameters (0 means no limit);</li>
 *   <li>at most {@code maxPerRepo} for one repository, whatever the query (0 means no limit).</li>
 * </ul>
 * <p>
 * Refused requests get a 503 at once, which costs RDF4J nothing; callers that race several
 * instances take another instance's answer. Requests that complete are never affected, other
 * than by being counted while they run.
 * <p>
 * Thread-safe. Requests that are never released (which should not happen) stop counting after
 * {@code staleAfterMillis}, so a lost release cannot block a query for good.
 */
public class ApiQueryGuard {

    /**
     * Outcome of {@link #admit(String, long)}.
     */
    public sealed interface Admission permits Admitted, Refused {
    }

    /**
     * The request may go ahead; pass this to {@link #release(Admitted, boolean, long)} when it ends.
     *
     * @param key          the request's key (query and parameters)
     * @param query        the query the request is for, without parameters; may be null
     * @param repo         the repository the query runs on; may be null
     * @param startMillis  when the request was admitted
     */
    public record Admitted(String key, String query, String repo, long startMillis) implements Admission {
    }

    /**
     * The request is refused.
     *
     * @param reason             why, for the response body and the log
     * @param retryAfterSeconds  when to try again, for the {@code Retry-After} header
     */
    public record Refused(String reason, long retryAfterSeconds) implements Admission {
    }

    private static final class Entry {
        final List<Admitted> inFlight = new ArrayList<>();
        long busyUntil;
    }

    /**
     * The evaluations of one query, or on one repository, that RDF4J is or may still be busy with.
     */
    private static final class Group {
        final List<Admitted> inFlight = new ArrayList<>();
        /** For each request that failed slowly: when RDF4J must have stopped evaluating it. */
        final List<Long> evaluatingUntil = new ArrayList<>();

        int load(long now, long staleAfterMillis) {
            inFlight.removeIf(a -> now - a.startMillis() >= staleAfterMillis);
            evaluatingUntil.removeIf(until -> until <= now);
            return inFlight.size() + evaluatingUntil.size();
        }

        /** @return how long until the first slowly failed request stops counting, or -1 if there is none */
        long millisUntilFirstFree(long now) {
            long first = -1;
            for (long until : evaluatingUntil) {
                if (first < 0 || until - now < first) {
                    first = until - now;
                }
            }
            return first;
        }
    }

    private final int maxIdenticalInFlight;
    private final int maxPerQuery;
    private final int maxPerRepo;
    private final long slowFailureMillis;
    private final long evaluationLimitMillis;
    private final long staleAfterMillis;
    private final Map<String, Entry> entries = new HashMap<>();
    private final Map<String, Group> queries = new HashMap<>();
    private final Map<String, Group> repos = new HashMap<>();

    /**
     * Creates a guard that limits identical requests only.
     *
     * @param maxIdenticalInFlight   how many identical requests may run at once; 0 for no limit
     * @param slowFailureMillis      how long a request must have run before its failure blocks
     *                               identical requests; 0 to never block after failures
     * @param evaluationLimitMillis  how long RDF4J may evaluate a query after it started
     * @param staleAfterMillis       after how long an unreleased request stops counting
     */
    public ApiQueryGuard(int maxIdenticalInFlight, long slowFailureMillis, long evaluationLimitMillis, long staleAfterMillis) {
        this(maxIdenticalInFlight, 0, 0, slowFailureMillis, evaluationLimitMillis, staleAfterMillis);
    }

    /**
     * Creates a guard.
     *
     * @param maxIdenticalInFlight   how many identical requests may run at once; 0 for no limit
     * @param maxPerQuery            how many evaluations of one query RDF4J may be busy with,
     *                               whatever the parameters; 0 for no limit
     * @param maxPerRepo             how many evaluations RDF4J may be busy with on one repository,
     *                               whatever the query; 0 for no limit
     * @param slowFailureMillis      how long a request must have run before its failure counts as
     *                               an evaluation that RDF4J is still busy with; 0 for never
     * @param evaluationLimitMillis  how long RDF4J may evaluate a query after it started
     * @param staleAfterMillis       after how long an unreleased request stops counting
     */
    public ApiQueryGuard(int maxIdenticalInFlight, int maxPerQuery, int maxPerRepo, long slowFailureMillis,
                         long evaluationLimitMillis, long staleAfterMillis) {
        this.maxIdenticalInFlight = maxIdenticalInFlight;
        this.maxPerQuery = maxPerQuery;
        this.maxPerRepo = maxPerRepo;
        this.slowFailureMillis = slowFailureMillis;
        this.evaluationLimitMillis = evaluationLimitMillis;
        this.staleAfterMillis = staleAfterMillis;
    }

    /**
     * Creates the guard configured by the environment: {@code NANOPUB_QUERY_MAX_IDENTICAL_IN_FLIGHT}
     * (default 3), {@code NANOPUB_QUERY_MAX_PER_QUERY_IN_FLIGHT} (default 16),
     * {@code NANOPUB_QUERY_MAX_PER_REPO_IN_FLIGHT} (default 64) and
     * {@code NANOPUB_QUERY_SLOW_FAILURE_SECONDS} (default 5), with the given
     * RDF4J evaluation limit. A non-positive limit means RDF4J has none, in which case 60 s is
     * assumed.
     *
     * @param queryTimeoutSeconds the {@code RDF4J_QUERY_TIMEOUT_SECONDS} in force
     * @return the configured guard
     */
    public static ApiQueryGuard fromEnvironment(int queryTimeoutSeconds) {
        long limitMillis = 1000L * (queryTimeoutSeconds > 0 ? queryTimeoutSeconds : 60);
        return new ApiQueryGuard(
                Utils.getEnvInt("NANOPUB_QUERY_MAX_IDENTICAL_IN_FLIGHT", 3),
                Utils.getEnvInt("NANOPUB_QUERY_MAX_PER_QUERY_IN_FLIGHT", 16),
                Utils.getEnvInt("NANOPUB_QUERY_MAX_PER_REPO_IN_FLIGHT", 64),
                1000L * Utils.getEnvInt("NANOPUB_QUERY_SLOW_FAILURE_SECONDS", 5),
                limitMillis,
                2 * limitMillis);
    }

    /**
     * Decides whether a request may go ahead, by the rules for identical requests only.
     *
     * @param key  the request's key: query and parameters
     * @param now  the current time in milliseconds
     * @return {@link Admitted} or {@link Refused}
     */
    public synchronized Admission admit(String key, long now) {
        return admit(key, null, null, now);
    }

    /**
     * Decides whether a request may go ahead.
     *
     * @param key    the request's key: query and parameters
     * @param query  the query the request is for, without parameters; null to skip the per-query limit
     * @param repo   the repository the query runs on; null to skip the per-repository limit
     * @param now    the current time in milliseconds
     * @return {@link Admitted} or {@link Refused}
     */
    public synchronized Admission admit(String key, String query, String repo, long now) {
        Entry e = entries.get(key);
        if (e != null) {
            e.inFlight.removeIf(a -> now - a.startMillis() >= staleAfterMillis);
            if (e.busyUntil > now) {
                return new Refused("an identical request ran for a long time without completing, and the database"
                        + " may still be evaluating it", seconds(e.busyUntil - now));
            }
            if (maxIdenticalInFlight > 0 && e.inFlight.size() >= maxIdenticalInFlight) {
                return new Refused(e.inFlight.size() + " identical requests are already running",
                        Math.max(1, seconds(slowFailureMillis)));
            }
        }
        Group q = maxPerQuery > 0 && query != null ? queries.computeIfAbsent(query, k -> new Group()) : null;
        if (q != null && q.load(now, staleAfterMillis) >= maxPerQuery) {
            return new Refused("the database is or may still be evaluating " + q.load(now, staleAfterMillis)
                    + " requests for this query", retryAfter(q, now));
        }
        Group r = maxPerRepo > 0 && repo != null ? repos.computeIfAbsent(repo, k -> new Group()) : null;
        if (r != null && r.load(now, staleAfterMillis) >= maxPerRepo) {
            return new Refused("the database is or may still be evaluating " + r.load(now, staleAfterMillis)
                    + " requests on the repository " + repo, retryAfter(r, now));
        }
        if (e == null) {
            e = new Entry();
            entries.put(key, e);
        }
        Admitted admitted = new Admitted(key, q == null ? null : query, r == null ? null : repo, now);
        e.inFlight.add(admitted);
        if (q != null) {
            q.inFlight.add(admitted);
        }
        if (r != null) {
            r.inFlight.add(admitted);
        }
        return admitted;
    }

    /**
     * Records the end of an admitted request. Call it exactly once per {@link Admitted}; further
     * calls are ignored.
     *
     * @param admitted   what {@link #admit(String, long)} returned
     * @param completed  whether a complete response with a non-error status was sent
     * @param now        the current time in milliseconds
     */
    public synchronized void release(Admitted admitted, boolean completed, long now) {
        Group q = admitted.query() == null ? null : queries.get(admitted.query());
        Group r = admitted.repo() == null ? null : repos.get(admitted.repo());
        if (q != null) {
            q.inFlight.remove(admitted);
        }
        if (r != null) {
            r.inFlight.remove(admitted);
        }
        Entry e = entries.get(admitted.key());
        if (e == null || !e.inFlight.remove(admitted)) {
            return;
        }
        long evaluatingUntil = admitted.startMillis() + evaluationLimitMillis;
        if (!completed && slowFailureMillis > 0 && now - admitted.startMillis() >= slowFailureMillis) {
            e.busyUntil = Math.max(e.busyUntil, evaluatingUntil);
            if (evaluatingUntil > now) {
                if (q != null) {
                    q.evaluatingUntil.add(evaluatingUntil);
                }
                if (r != null) {
                    r.evaluatingUntil.add(evaluatingUntil);
                }
            }
        }
        if (e.inFlight.isEmpty() && e.busyUntil <= now) {
            entries.remove(admitted.key());
        }
    }

    /**
     * Drops entries with nothing running and no block in force, and requests that stopped counting.
     *
     * @param now the current time in milliseconds
     */
    public synchronized void purge(long now) {
        entries.values().removeIf(e -> {
            e.inFlight.removeIf(a -> now - a.startMillis() >= staleAfterMillis);
            return e.inFlight.isEmpty() && e.busyUntil <= now;
        });
        queries.values().removeIf(g -> g.load(now, staleAfterMillis) == 0);
        repos.values().removeIf(g -> g.load(now, staleAfterMillis) == 0);
    }

    /**
     * @return the number of keys currently tracked (for tests and metrics)
     */
    synchronized int trackedKeys() {
        return entries.size();
    }

    /**
     * @return the number of queries and repositories currently tracked (for tests)
     */
    synchronized int trackedGroups() {
        return queries.size() + repos.size();
    }

    private long retryAfter(Group g, long now) {
        long free = g.millisUntilFirstFree(now);
        return Math.max(1, seconds(free > 0 ? Math.min(free, slowFailureMillis) : slowFailureMillis));
    }

    private static long seconds(long millis) {
        return (millis + 999) / 1000;
    }

}
