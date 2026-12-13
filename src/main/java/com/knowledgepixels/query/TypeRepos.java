package com.knowledgepixels.query;

import org.eclipse.rdf4j.common.transaction.IsolationLevels;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
import org.eclipse.rdf4j.query.BindingSet;
import org.eclipse.rdf4j.query.QueryLanguage;
import org.eclipse.rdf4j.query.TupleQueryResult;
import org.eclipse.rdf4j.repository.RepositoryConnection;
import org.eclipse.rdf4j.repository.RepositoryResult;
import org.nanopub.vocabulary.NPA;
import org.nanopub.vocabulary.NPX;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.LongSupplier;

/**
 * Decides when a nanopub type gets its {@code type_} repo (issue #275).
 *
 * <p>Every http(s) type gets a repo, and none is ever refused, but new ones are created
 * at a bounded rate. On 2026-12-11 one publisher's 5,100 nanopubs carried 2,000 new types,
 * and creating 2,000 repos in under two hours stalled three instances.
 *
 * <p>A type is in one of these states:
 * <ul>
 *   <li><b>active</b>: the loader writes to its repo. This is every type whose repo
 *       exists, plus new types admitted right away while the allowance lasts.</li>
 *   <li><b>pending</b>: a new type that arrived when the allowance was used up. The
 *       loader skips its repo; everything else of the nanopub is loaded as usual.</li>
 *   <li><b>building</b>: active, and {@link #tick()} is filling in the nanopubs that
 *       were loaded while it was pending. {@link ShardReconciler} doesn't check such a
 *       repo yet.</li>
 * </ul>
 * Pending and building are stored in the admin repo, so they survive a restart.
 *
 * <p>The allowance is a token bucket: {@link #burst()} new types at once, then one every
 * {@link #intervalMillis()}. Pending types are admitted in turn per publisher, so one
 * publisher's backlog doesn't hold up the others. No pacing during the initial load,
 * where nothing reads the store yet.
 *
 * <p>A pending type becomes active under {@link #loadLock()}'s write lock, which waits
 * for the loads in flight. Every load that skipped the repo has then written {@code meta},
 * which is where the nanopubs to fill in are listed from, and every later load writes to
 * the repo itself. Filling in re-runs the regular idempotent load, as the reconciler's
 * repairs do, so retractions reach the repo the same way.
 */
final class TypeRepos {

    private TypeRepos() {
    }

    private static final Logger logger = LoggerFactory.getLogger(TypeRepos.class);
    private static final ValueFactory vf = SimpleValueFactory.getInstance();

    /** Admin-repo marker {@code <type> npa:hasTypeRepoState "pending"|"building"}. */
    static final IRI HAS_TYPE_REPO_STATE = vf.createIRI(NPA.NAMESPACE + "hasTypeRepoState");

    /** Admin-repo marker with the pubkey hash of the publisher whose nanopub brought the type. */
    static final IRI HAS_TYPE_REPO_REQUESTER = vf.createIRI(NPA.NAMESPACE + "hasTypeRepoRequester");

    private static final String PENDING = "pending";
    private static final String BUILDING = "building";
    private static final String UNKNOWN_REQUESTER = "";
    private static final int CHUNK_SIZE = 200;

    /** How long a build waits for the loads in flight before it tries again on a later tick. */
    static long flipLockTimeoutMillis = 60_000;

    private static final ReentrantReadWriteLock loadLock = new ReentrantReadWriteLock();

    // All state below is guarded by the class monitor.
    private static boolean initialized = false;
    private static final Set<String> activeRepos = new HashSet<>();
    private static final Map<String, IRI> pendingTypes = new HashMap<>();
    private static final LinkedHashMap<String, ArrayDeque<String>> pendingByRequester = new LinkedHashMap<>();
    private static final Map<String, IRI> buildingTypes = new LinkedHashMap<>();
    private static double tokens;
    private static long lastRefillMillis;

    // Seams for tests.
    static LongSupplier clock = System::currentTimeMillis;
    static Boolean pacingOverride = null;
    static Integer burstOverride = null;
    static Long intervalMillisOverride = null;

    /**
     * New types admitted at once before pacing starts.
     * {@code NANOPUB_QUERY_TYPE_REPO_BURST}, default 30.
     */
    static int burst() {
        if (burstOverride != null) {
            return burstOverride;
        }
        return Math.max(0, Utils.getEnvInt("NANOPUB_QUERY_TYPE_REPO_BURST", 30));
    }

    /**
     * Time between two new type repos once the burst is used up.
     * {@code NANOPUB_QUERY_TYPE_REPO_INTERVAL_SECONDS}, default 30; 0 switches pacing off.
     */
    static long intervalMillis() {
        if (intervalMillisOverride != null) {
            return intervalMillisOverride;
        }
        return Math.max(0, Utils.getEnvInt("NANOPUB_QUERY_TYPE_REPO_INTERVAL_SECONDS", 30)) * 1000L;
    }

    /**
     * Held (read side) by the loader for the whole load of a nanopub; see the class comment.
     */
    static Lock loadLock() {
        return loadLock.readLock();
    }

    static String repoName(IRI typeIri) {
        return "type_" + Utils.createHash(typeIri);
    }

    /**
     * Whether the loader writes to this type's repo. A type seen for the first time is
     * admitted here, or made pending if the allowance is used up.
     *
     * @param typeIri   a type that passed {@link NanopubLoader#isShardableType}
     * @param requester pubkey hash of the publisher of the nanopub being loaded, or null
     */
    static boolean isActive(IRI typeIri, String requester) {
        String repoName = repoName(typeIri);
        synchronized (TypeRepos.class) {
            if (!ensureInitialized()) {
                // The store can't say which repos exist: behave as before #275.
                return true;
            }
            if (pendingTypes.containsKey(repoName)) {
                return false;
            }
            if (activeRepos.contains(repoName)) {
                return true;
            }
            if (!pacingApplies() || takeToken()) {
                activeRepos.add(repoName);
                return true;
            }
            String req = requester == null ? UNKNOWN_REQUESTER : requester;
            persist(typeIri, PENDING, req);
            addPending(repoName, typeIri, req);
            logger.info("New type <{}>: its repo {} is created later ({} waiting)", typeIri, repoName, pendingTypes.size());
            return false;
        }
    }

    /**
     * Whether the type's repo is expected to hold every nanopub of the type: active and
     * not being filled in.
     */
    static boolean isReady(IRI typeIri) {
        String repoName = repoName(typeIri);
        synchronized (TypeRepos.class) {
            if (!ensureInitialized()) {
                return true;
            }
            return activeRepos.contains(repoName) && !buildingTypes.containsKey(repoName);
        }
    }

    /** Number of types waiting for their repo, including those being filled in. */
    static int waitingCount() {
        synchronized (TypeRepos.class) {
            return pendingTypes.size() + buildingTypes.size();
        }
    }

    /**
     * Creates and fills the repos of waiting types, as far as the allowance goes. Called
     * periodically from a single thread.
     */
    static void tick() {
        if (NanopubLoader.writesSuspended()) {
            return;
        }
        List<Map.Entry<String, IRI>> resumed;
        synchronized (TypeRepos.class) {
            if (!ensureInitialized()) {
                return;
            }
            resumed = new ArrayList<>(buildingTypes.entrySet());
        }
        // Builds a restart or a failure interrupted come first, and cost no allowance.
        for (Map.Entry<String, IRI> e : resumed) {
            if (!build(e.getKey(), e.getValue())) {
                return;
            }
        }
        while (!NanopubLoader.writesSuspended()) {
            String repoName;
            IRI typeIri;
            synchronized (TypeRepos.class) {
                repoName = nextPending();
                if (repoName == null || (pacingApplies() && !takeToken())) {
                    return;
                }
                typeIri = pendingTypes.get(repoName);
            }
            if (!activate(repoName, typeIri)) {
                synchronized (TypeRepos.class) {
                    tokens = Math.min(capacity(), tokens + 1);
                }
                return;
            }
            if (!build(repoName, typeIri)) {
                return;
            }
        }
    }

    /**
     * Turns a pending type into a building one, at a moment when no load is in flight.
     */
    private static boolean activate(String repoName, IRI typeIri) {
        Lock writeLock = loadLock.writeLock();
        try {
            if (!writeLock.tryLock(flipLockTimeoutMillis, TimeUnit.MILLISECONDS)) {
                logger.info("Loads in flight for over {} ms; creating type repo {} later", flipLockTimeoutMillis, repoName);
                return false;
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        }
        try {
            synchronized (TypeRepos.class) {
                persist(typeIri, BUILDING, null);
                removePending(repoName);
                buildingTypes.put(repoName, typeIri);
                activeRepos.add(repoName);
            }
            return true;
        } catch (Exception ex) {
            logger.warn("Could not record type repo {} as building; trying again later: {}", repoName, ex.getMessage(), ex);
            return false;
        } finally {
            writeLock.unlock();
        }
    }

    /**
     * Loads every nanopub of the type that its repo doesn't hold yet, then marks the type
     * as ready. Leaves it as building on any failure, to be retried on the next tick.
     */
    private static boolean build(String repoName, IRI typeIri) {
        int filled = 0;
        try {
            List<IRI> npIds = new ArrayList<>();
            for (IRI npId : fetchNanopubsOfType(typeIri)) {
                if (NanopubLoader.isShardableType(typeIri, npId)) {
                    npIds.add(npId);
                }
            }
            for (int i = 0; i < npIds.size(); i += CHUNK_SIZE) {
                List<IRI> chunk = npIds.subList(i, Math.min(npIds.size(), i + CHUNK_SIZE));
                List<IRI> missing = new ArrayList<>(chunk);
                missing.removeAll(ShardReconciler.fetchPresentNanopubs(repoName, chunk));
                if (missing.isEmpty()) {
                    continue;
                }
                Map<IRI, String> pubkeyHashes = ShardReconciler.fetchPubkeyHashes("meta", missing);
                for (IRI npId : missing) {
                    String pubkeyHash = pubkeyHashes.get(npId);
                    if (pubkeyHash == null) {
                        throw new IllegalStateException("no pubkey hash in repo 'meta' for <" + npId + ">");
                    }
                    NanopubLoader.load(ShardReconciler.reconstructNanopub("pubkey_" + pubkeyHash, npId), -1);
                }
                Set<IRI> present = ShardReconciler.fetchPresentNanopubs(repoName, missing);
                if (!present.containsAll(missing)) {
                    missing.removeAll(present);
                    throw new IllegalStateException(missing.size() + " nanopub(s) still missing after re-load, e.g. <" + missing.getFirst() + ">");
                }
                filled += missing.size();
            }
        } catch (Exception ex) {
            logger.warn("Could not fill type repo {} for <{}>; trying again later: {}", repoName, typeIri, ex.getMessage(), ex);
            return false;
        }
        synchronized (TypeRepos.class) {
            try {
                persist(typeIri, null, null);
            } catch (Exception ex) {
                logger.warn("Could not record type repo {} as ready; trying again later: {}", repoName, ex.getMessage(), ex);
                return false;
            }
            buildingTypes.remove(repoName);
            logger.info("Type repo {} for <{}> is ready; filled in {} nanopub(s), {} type(s) still waiting", repoName, typeIri, filled, pendingTypes.size() + buildingTypes.size());
        }
        return true;
    }

    private static List<IRI> fetchNanopubsOfType(IRI typeIri) {
        List<IRI> npIds = new ArrayList<>();
        // No ORDER BY: rdf4j 6.0.0 fails to sort more than 10,000 rows, and the order doesn't matter.
        try (RepositoryConnection conn = TripleStore.get().getRepoConnection("meta");
             TupleQueryResult r = conn.prepareTupleQuery(QueryLanguage.SPARQL,
                     "SELECT ?np WHERE { graph <" + NPA.GRAPH + "> { ?np <" + NPX.HAS_NANOPUB_TYPE + "> <" + typeIri + "> } }").evaluate()) {
            while (r.hasNext()) {
                BindingSet b = r.next();
                if (b.getValue("np") instanceof IRI npId) {
                    npIds.add(npId);
                }
            }
        }
        return npIds;
    }

    private static boolean pacingApplies() {
        if (pacingOverride != null) {
            return pacingOverride;
        }
        if (intervalMillis() <= 0) {
            return false;
        }
        StatusController.State state = StatusController.get().getState().state;
        return state == StatusController.State.READY || state == StatusController.State.LOADING_UPDATES;
    }

    /** The bucket holds at least one token, so that a burst of 0 still admits one type per interval. */
    private static int capacity() {
        return Math.max(1, burst());
    }

    private static boolean takeToken() {
        long now = clock.getAsLong();
        long interval = intervalMillis();
        if (interval > 0 && now > lastRefillMillis) {
            tokens = Math.min(capacity(), tokens + (now - lastRefillMillis) / (double) interval);
        }
        lastRefillMillis = now;
        if (tokens >= 1) {
            tokens -= 1;
            return true;
        }
        return false;
    }

    private static void addPending(String repoName, IRI typeIri, String requester) {
        pendingTypes.put(repoName, typeIri);
        pendingByRequester.computeIfAbsent(requester, k -> new ArrayDeque<>()).add(repoName);
    }

    /** Removes a pending type; its publisher goes to the back of the line. */
    private static void removePending(String repoName) {
        pendingTypes.remove(repoName);
        for (var it = pendingByRequester.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, ArrayDeque<String>> e = it.next();
            if (e.getValue().remove(repoName)) {
                it.remove();
                if (!e.getValue().isEmpty()) {
                    pendingByRequester.put(e.getKey(), e.getValue());
                }
                return;
            }
        }
    }

    /** The oldest pending type of the publisher whose turn it is. */
    private static String nextPending() {
        for (ArrayDeque<String> queue : pendingByRequester.values()) {
            return queue.peekFirst();
        }
        return null;
    }

    private static boolean ensureInitialized() {
        if (initialized) {
            return true;
        }
        Set<String> repoNames = TripleStore.get().getRepositoryNames();
        if (repoNames == null) {
            return false;
        }
        List<Statement> states = new ArrayList<>();
        Map<IRI, String> requesters = new HashMap<>();
        try (RepositoryConnection conn = TripleStore.get().getAdminRepoConnection()) {
            try (RepositoryResult<Statement> r = conn.getStatements(null, HAS_TYPE_REPO_STATE, null, NPA.GRAPH)) {
                r.forEach(states::add);
            }
            try (RepositoryResult<Statement> r = conn.getStatements(null, HAS_TYPE_REPO_REQUESTER, null, NPA.GRAPH)) {
                r.forEach(st -> {
                    if (st.getSubject() instanceof IRI typeIri) {
                        requesters.put(typeIri, st.getObject().stringValue());
                    }
                });
            }
        }
        for (String repoName : repoNames) {
            if (repoName.startsWith("type_")) {
                activeRepos.add(repoName);
            }
        }
        for (Statement st : states) {
            if (!(st.getSubject() instanceof IRI typeIri)) {
                continue;
            }
            String repoName = repoName(typeIri);
            if (PENDING.equals(st.getObject().stringValue())) {
                // A pending type has no repo of its own making; one that exists anyway
                // (rdf4j creates a repo on first access) must not count as active.
                activeRepos.remove(repoName);
                addPending(repoName, typeIri, requesters.getOrDefault(typeIri, UNKNOWN_REQUESTER));
            } else {
                activeRepos.add(repoName);
                buildingTypes.put(repoName, typeIri);
            }
        }
        tokens = burst();
        lastRefillMillis = clock.getAsLong();
        initialized = true;
        if (!pendingTypes.isEmpty() || !buildingTypes.isEmpty()) {
            logger.info("Type repos waiting from before the restart: {} pending, {} being filled", pendingTypes.size(), buildingTypes.size());
        }
        return true;
    }

    /** Replaces the type's markers in the admin repo; a null state removes them. */
    private static void persist(IRI typeIri, String state, String requester) {
        try (RepositoryConnection conn = TripleStore.get().getAdminRepoConnection()) {
            // Written only under the class monitor; see NanopubLoader#repoWriteLocks for why
            // SERIALIZABLE is avoided.
            conn.begin(IsolationLevels.SNAPSHOT);
            conn.remove(typeIri, HAS_TYPE_REPO_STATE, null, NPA.GRAPH);
            if (state == null) {
                conn.remove(typeIri, HAS_TYPE_REPO_REQUESTER, null, NPA.GRAPH);
            } else {
                conn.add(typeIri, HAS_TYPE_REPO_STATE, vf.createLiteral(state), NPA.GRAPH);
                if (requester != null) {
                    conn.add(typeIri, HAS_TYPE_REPO_REQUESTER, vf.createLiteral(requester), NPA.GRAPH);
                }
            }
            conn.commit();
        }
    }

    /** Forgets the in-memory state, so that the next call reads it from the store again. */
    static void resetForTesting() {
        synchronized (TypeRepos.class) {
            initialized = false;
            activeRepos.clear();
            pendingTypes.clear();
            pendingByRequester.clear();
            buildingTypes.clear();
            tokens = 0;
            lastRefillMillis = 0;
            clock = System::currentTimeMillis;
            pacingOverride = null;
            burstOverride = null;
            intervalMillisOverride = null;
            flipLockTimeoutMillis = 60_000;
        }
    }

}
