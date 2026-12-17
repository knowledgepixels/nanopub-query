package com.knowledgepixels.query;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.impl.LinkedHashModel;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.query.BindingSet;
import org.eclipse.rdf4j.query.QueryLanguage;
import org.eclipse.rdf4j.query.TupleQueryResult;
import org.eclipse.rdf4j.repository.RepositoryConnection;
import org.eclipse.rdf4j.repository.RepositoryResult;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.eclipse.rdf4j.rio.Rio;
import org.junit.jupiter.api.Test;
import org.nanopub.vocabulary.NPA;

import com.knowledgepixels.query.vocabulary.GEN;
import com.knowledgepixels.query.vocabulary.NPAT;
import com.knowledgepixels.query.vocabulary.SpacesVocab;

/**
 * Replays an export of the space records of a live instance through
 * {@link AuthorityResolver}, to check on real data what the unit tests check on small
 * cases. It has two parts.
 *
 * <p><b>Arrival order</b> ({@link #arrivalOrderDoesNotChangeTheState}). The records are
 * loaded in the order the instance loaded them and in random orders, in batches, with one
 * incremental cycle per batch. The state after the last cycle is compared with a build
 * from scratch over the same records, as whole graphs and by who holds what.
 *
 * <p><b>Injected records</b> ({@link #injectedRecordsHaveTheExpectedEffect}). Generated
 * records are added to the real ones: grants, revocations, attachments, definitions and
 * retractions signed by an agent without a role or by holders of too low a role, which
 * must leave every existing space as it was, and records signed with the needed role,
 * whose effect is reported. See {@link #CLASSES}.
 *
 * <p>Both parts are skipped unless {@code -Dspaces.experiment.data=<dir>} names a
 * directory with these N-Triples exports, which
 * {@code scripts/export-spaces-replay-input.sh} writes:
 * <ul>
 *   <li>{@code spaces-extraction.nt}: the {@code npa:spacesGraph} of the spaces repo</li>
 *   <li>{@code spaces-admin.nt}: the {@code npa:graph} of the spaces repo</li>
 *   <li>{@code trust-state.nt}: the current trust-state graph of the trust repo</li>
 *   <li>{@code trust-state-graph.txt}: that graph's IRI</li>
 *   <li>{@code meta-introductions.nt}: the introduction rows of the meta repo</li>
 *   <li>{@code live-state.nt} (optional): the state graph the instance held, which the
 *       build from scratch is then compared with</li>
 * </ul>
 *
 * <p>The records are grouped by nanopub. A nanopub "arrives" by adding its admin-graph
 * triples (with a new load number) and its extraction rows, which is what the loader
 * writes when it loads that nanopub. The trust state and the introductions are held
 * fixed.
 *
 * <p>Options, all as system properties with the prefix {@code spaces.experiment.}:
 * <ul>
 *   <li>{@code part}: {@code inject} runs the second part, anything else the first</li>
 *   <li>{@code out}: where the reports go (default {@code <dir>/results})</li>
 *   <li>{@code runs} (default 100) and {@code seedFrom} (default 0): the random orders,
 *       one per seed</li>
 *   <li>{@code batches} (default 20): cycles per order. With 1, each order is one build
 *       from scratch, which tests that build alone</li>
 *   <li>{@code mode}: {@code incremental} (default) never rebuilds before the end;
 *       {@code flagged} runs the flagged rebuild after each cycle, as the periodic
 *       worker does</li>
 *   <li>{@code skipHistoric}: leave out the order the instance loaded the records in</li>
 *   <li>{@code subset}: {@code additions} leaves out every nanopub that takes something
 *       away (one that invalidates another or is invalidated, a revocation, a
 *       detachment, a deactivating preset assignment, and preset assignments that
 *       compete for one preset and resource), so that no cycle has anything to remove</li>
 *   <li>{@code classes}: the injection classes to run, by their three-character codes,
 *       separated by commas (default: all)</li>
 * </ul>
 *
 * <p>Each part writes its reports first and asserts afterwards. What is asserted:
 * a build from scratch gives the same graph in every order; a state that was rebuilt
 * because a cycle flagged it equals the build from scratch; a sequence of cycles in which
 * none flagged a rebuild recognizes the same role holders, attached roles, aliases,
 * sub-space links, maintained resources and preset assignments as the build from scratch;
 * and no unauthorized class loses or gains an entry among those that existed before.
 * Between a flagged cycle and its rebuild the state may differ, and the graphs of
 * unflagged cycles may differ in rows that change none of the above (which grant record
 * backs an admin, the tag on a derived sub-space link). These are reported, not asserted.
 *
 * <p>A build from scratch over a few thousand nanopubs takes about a minute in the
 * in-memory store, and an order with 20 cycles several minutes, so long series are best
 * run as separate JVMs through {@link #main}, one range of seeds each.
 */
class ResolverReplayExperimentTest {

    private static final String DATA = System.getProperty("spaces.experiment.data");
    private static final ValueFactory vf = SimpleValueFactory.getInstance();

    private static final String SPACES = "spaces";
    private static final String TRUST = "trust";
    private static final String META = "meta";

    /** The projections of a state that say who holds what. Each row of a query is one entry. */
    private static final Map<String, String> PROJECTIONS = new LinkedHashMap<>();
    static {
        String p = "PREFIX npa: <" + NPA.NAMESPACE + "> PREFIX gen: <" + GEN.NAMESPACE + "> ";
        PROJECTIONS.put("role", p + "SELECT DISTINCT ?ref ?agent ?tier ?role ?st WHERE { GRAPH <%s> { "
                + "?ri a gen:RoleInstantiation ; npa:forSpaceRef ?ref ; npa:forAgent ?agent ; npa:hasRoleType ?tier . "
                + "OPTIONAL { ?ri gen:hasRole ?role } OPTIONAL { ?ri npa:trustStatus ?st } } }");
        PROJECTIONS.put("attachedRole", p + "SELECT DISTINCT ?ref ?role WHERE { GRAPH <%s> { "
                + "?ra a gen:RoleAssignment ; npa:forSpaceRef ?ref ; gen:hasRole ?role } }");
        PROJECTIONS.put("alias", p + "SELECT DISTINCT ?alias ?ref WHERE { GRAPH <%s> { ?alias npa:sameAsSpace ?ref } }");
        PROJECTIONS.put("subSpace", p + "SELECT DISTINCT ?child ?parent WHERE { GRAPH <%s> { ?child npa:isSubSpaceOf ?parent } }");
        PROJECTIONS.put("maintainedResource", p + "SELECT DISTINCT ?res ?space WHERE { GRAPH <%s> { ?res npa:isMaintainedBy ?space } }");
        PROJECTIONS.put("governingRef", p + "SELECT DISTINCT ?x ?ref WHERE { GRAPH <%s> { ?x npa:hasGoverningSpaceRef ?ref } }");
        PROJECTIONS.put("presetAssignment", p + "SELECT DISTINCT ?pa ?ref WHERE { GRAPH <%s> { "
                + "?pa a npa:PresetAssignment ; npa:forSpaceRef ?ref } }");
        PROJECTIONS.put("pendingAccount", p + "SELECT DISTINCT ?agent ?key WHERE { GRAPH <%s> { "
                + "?a a npa:PendingAccountState ; npa:agent ?agent ; npa:pubkey ?key } }");
    }

    // ---------------- the frozen input ----------------

    /** One nanopub's contribution to the spaces repo. */
    private static final class Record {
        final IRI np;
        long originalLoadNumber = -1;
        final List<Statement> admin = new ArrayList<>();        // without the load number
        final List<Statement> extraction = new ArrayList<>();
        /** Whether this nanopub takes something away: see {@link #loadInput}. */
        boolean negative;
        Record(IRI np) { this.np = np; }
    }

    private static final class Input {
        final List<Record> records = new ArrayList<>();   // sorted by original load number
        Model trust;
        Model introductions;
        String trustHash;
        int droppedExtractionRows;
        int otherAdminSubjects;
    }

    private static Model parse(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return Rio.parse(in, "", RDFFormat.NTRIPLES);
        }
    }

    private static Input loadInput(Path dir) throws IOException {
        Input input = new Input();
        input.trust = parse(dir.resolve("trust-state.nt"));
        input.introductions = parse(dir.resolve("meta-introductions.nt"));
        String g = Files.readString(dir.resolve("trust-state-graph.txt")).trim();
        input.trustHash = g.substring(g.lastIndexOf('/') + 1);

        Map<Resource, Record> byNp = new LinkedHashMap<>();
        Model admin = parse(dir.resolve("spaces-admin.nt"));
        for (Statement st : admin.getStatements(null, NPA.HAS_LOAD_NUMBER, null)) {
            Record r = new Record((IRI) st.getSubject());
            r.originalLoadNumber = Long.parseLong(st.getObject().stringValue());
            byNp.put(st.getSubject(), r);
        }
        Set<Resource> other = new LinkedHashSet<>();
        for (Statement st : admin) {
            if (st.getPredicate().equals(NPA.HAS_LOAD_NUMBER)) continue;
            Record r = byNp.get(st.getSubject());
            if (r == null) { other.add(st.getSubject()); continue; }
            r.admin.add(st);
        }
        input.otherAdminSubjects = other.size();

        Model extraction = parse(dir.resolve("spaces-extraction.nt"));
        // Space refs carry no npa:viaNanopub: the extractor writes them together with each
        // space definition that names them, so they arrive with those definitions.
        Map<Resource, List<Statement>> refTriples = new LinkedHashMap<>();
        for (Resource ref : extraction.filter(null, RDF.TYPE, SpacesVocab.SPACE_REF).subjects()) {
            refTriples.put(ref, new ArrayList<>(extraction.filter(ref, null, null)));
        }
        for (Resource row : extraction.subjects()) {
            if (refTriples.containsKey(row)) continue;
            Resource np = null;
            for (Statement st : extraction.getStatements(row, SpacesVocab.VIA_NANOPUB, null)) {
                np = (Resource) st.getObject();
            }
            Record r = (np == null) ? null : byNp.get(np);
            if (r == null) { input.droppedExtractionRows++; continue; }
            for (Statement st : extraction.getStatements(row, null, null)) {
                r.extraction.add(st);
                if (st.getPredicate().equals(SpacesVocab.FOR_SPACE_REF) && refTriples.containsKey(st.getObject())) {
                    r.extraction.addAll(refTriples.get(st.getObject()));
                }
            }
        }
        // Records that take something away: a nanopub that invalidates another or is
        // invalidated, a role revocation, a role detachment, a deactivating preset assignment.
        IRI invalidates = vf.createIRI("http://purl.org/nanopub/x/invalidates");
        IRI isActivated = vf.createIRI(NPA.NAMESPACE, "isActivated");
        for (Statement st : admin.getStatements(null, invalidates, null)) {
            Record a = byNp.get(st.getSubject()), b = byNp.get(st.getObject());
            if (a != null) a.negative = true;
            if (b != null) b.negative = true;
        }
        for (Record r : byNp.values()) {
            for (Statement st : r.extraction) {
                if (st.getPredicate().equals(RDF.TYPE) && (st.getObject().equals(SpacesVocab.ROLE_REVOCATION)
                        || st.getObject().stringValue().equals(NPA.NAMESPACE + "RoleDetachment"))) r.negative = true;
                if (st.getPredicate().equals(isActivated) && st.getObject().stringValue().equals("false")) r.negative = true;
            }
        }
        // Preset assignments are latest-wins for one preset and resource, so a second
        // assignment of the same pair replaces the first, whatever it says.
        IRI ofPreset = vf.createIRI(NPA.NAMESPACE, "ofPreset"), forResource = vf.createIRI(NPA.NAMESPACE, "forResource");
        Map<String, List<Record>> presetPairs = new HashMap<>();
        for (Record r : byNp.values()) {
            Map<Resource, String[]> rows = new HashMap<>();
            for (Statement st : r.extraction) {
                if (st.getPredicate().equals(ofPreset)) rows.computeIfAbsent(st.getSubject(), k -> new String[2])[0] = st.getObject().stringValue();
                if (st.getPredicate().equals(forResource)) rows.computeIfAbsent(st.getSubject(), k -> new String[2])[1] = st.getObject().stringValue();
            }
            for (String[] pair : rows.values()) {
                if (pair[0] != null && pair[1] != null) presetPairs.computeIfAbsent(pair[0] + " " + pair[1], k -> new ArrayList<>()).add(r);
            }
        }
        for (List<Record> rs : presetPairs.values()) {
            if (rs.size() > 1) for (Record r : rs) r.negative = true;
        }
        if ("additions".equals(System.getProperty("spaces.experiment.subset"))) {
            byNp.values().removeIf(r -> r.negative);
        }
        input.records.addAll(byNp.values());
        input.records.sort((a, b) -> Long.compare(a.originalLoadNumber, b.originalLoadNumber));
        return input;
    }

    // ---------------- driving the resolver ----------------

    private static void reset(Class<?> cls, String fieldName) throws Exception {
        Field f = cls.getDeclaredField(fieldName);
        f.setAccessible(true);
        f.set(null, null);
    }

    private static void seedFixedInputs(InMemoryTripleStore store, Input input) {
        try (RepositoryConnection c = store.connection(TRUST)) {
            c.add(input.trust, NPAT.forHash(input.trustHash));
        }
        try (RepositoryConnection c = store.connection(META)) {
            c.add(input.introductions, NPA.GRAPH);
        }
    }

    /** Adds what the loader writes for these nanopubs, numbering them from {@code firstLoadNumber}. */
    private static long arrive(InMemoryTripleStore store, List<Record> batch, long firstLoadNumber) {
        long ln = firstLoadNumber;
        try (RepositoryConnection c = store.connection(SPACES)) {
            c.begin();
            for (Record r : batch) {
                c.add(r.np, NPA.HAS_LOAD_NUMBER, vf.createLiteral(ln++), NPA.GRAPH);
                c.add(r.admin, NPA.GRAPH);
                c.add(r.extraction, SpacesVocab.SPACES_GRAPH);
            }
            c.remove(NPA.THIS_REPO, SpacesVocab.CURRENT_LOAD_COUNTER, null, NPA.GRAPH);
            c.add(NPA.THIS_REPO, SpacesVocab.CURRENT_LOAD_COUNTER, vf.createLiteral(ln - 1), NPA.GRAPH);
            c.commit();
        }
        return ln;
    }

    /** A state reduced to what can be compared across builds. */
    private static final class StateView {
        final Set<String> triples = new TreeSet<>();
        final Map<String, Set<String>> projections = new LinkedHashMap<>();
    }

    private static StateView view(InMemoryTripleStore store, IRI graph) {
        StateView v = new StateView();
        String graphName = graph.stringValue().substring(SpacesVocab.NPASS_NAMESPACE.length());
        try (RepositoryConnection c = store.connection(SPACES)) {
            try (RepositoryResult<Statement> all = c.getStatements(null, null, null, graph)) {
                List<Statement> statements = new ArrayList<>();
                while (all.hasNext()) statements.add(all.next());
                v.triples.addAll(normalizedTriples(statements, graphName));
            }
            for (Map.Entry<String, String> e : PROJECTIONS.entrySet()) {
                Set<String> rows = new TreeSet<>();
                String q = e.getValue().formatted(graph);
                try (TupleQueryResult r = c.prepareTupleQuery(QueryLanguage.SPARQL, q).evaluate()) {
                    List<String> names = r.getBindingNames();
                    while (r.hasNext()) {
                        BindingSet b = r.next();
                        StringBuilder sb = new StringBuilder();
                        for (String n : names) {
                            sb.append(b.hasBinding(n) ? b.getValue(n).stringValue() : "-").append('\t');
                        }
                        rows.add(sb.toString().trim());
                    }
                }
                v.projections.put(e.getKey(), rows);
            }
        }
        return v;
    }

    /**
     * The triples of a state graph in a form that two state graphs can be compared in.
     * Bookkeeping stamps are left out. Some row IRIs embed the name of the state graph,
     * which is replaced. The IRI of an account row is a hash that includes that name, so
     * an account row is named by its agent and key instead.
     */
    private static Set<String> normalizedTriples(Iterable<Statement> statements, String graphName) {
        IRI agent = vf.createIRI(NPA.NAMESPACE, "agent"), pubkey = vf.createIRI(NPA.NAMESPACE, "pubkey");
        String accountNs = NPA.NAMESPACE + "accountstate/";
        Map<String, String[]> accounts = new HashMap<>();
        for (Statement st : statements) {
            String s = st.getSubject().stringValue();
            if (!s.startsWith(accountNs)) continue;
            if (st.getPredicate().equals(agent)) accounts.computeIfAbsent(s, k -> new String[2])[0] = st.getObject().stringValue();
            if (st.getPredicate().equals(pubkey)) accounts.computeIfAbsent(s, k -> new String[2])[1] = st.getObject().stringValue();
        }
        Set<String> out = new TreeSet<>();
        for (Statement st : statements) {
            if (isBookkeeping(st.getPredicate())) continue;
            String s = st.getSubject().stringValue();
            String[] a = accounts.get(s);
            if (a != null) s = "ACCOUNT(" + a[0] + "|" + a[1] + ")";
            out.add((s + " " + st.getPredicate() + " " + st.getObject()).replace(graphName, "STATE"));
        }
        return out;
    }

    private static boolean isBookkeeping(IRI p) {
        return p.equals(SpacesVocab.PROCESSED_UP_TO) || p.equals(SpacesVocab.PENDING_SCANNED_UP_TO)
                || p.equals(SpacesVocab.STATE_TRIPLE_COUNT);
    }

    private static Set<String> minus(Set<String> a, Set<String> b) {
        Set<String> d = new TreeSet<>(a);
        d.removeAll(b);
        return d;
    }

    private static StateView buildFromScratch(Input input, List<Record> order) throws Exception {
        reset(AuthorityResolver.class, "instance");
        reset(TrustStateRegistry.class, "instance");
        try (InMemoryTripleStore store = new InMemoryTripleStore()) {
            seedFixedInputs(store, input);
            arrive(store, order, 1);
            AuthorityResolver.get().runFullBuild(input.trustHash);
            return view(store, AuthorityResolver.get().getCurrentSpaceStateGraph());
        }
    }

    private record RunResult(StateView end, StateView afterRebuild, boolean flagAtEnd, int flaggedCycles, int rebuilds) {}

    private static RunResult replay(Input input, List<Record> order, int batches, boolean rebuildWhenFlagged)
            throws Exception {
        reset(AuthorityResolver.class, "instance");
        reset(TrustStateRegistry.class, "instance");
        try (InMemoryTripleStore store = new InMemoryTripleStore()) {
            seedFixedInputs(store, input);
            AuthorityResolver resolver = AuthorityResolver.get();
            long next = 1;
            int flaggedCycles = 0, rebuilds = 0;
            int size = (int) Math.ceil(order.size() / (double) batches);
            for (int from = 0; from < order.size(); from += size) {
                next = arrive(store, order.subList(from, Math.min(order.size(), from + size)), next);
                if (from == 0) {
                    resolver.runFullBuild(input.trustHash);
                } else {
                    resolver.runIncrementalCycle(resolver.getCurrentSpaceStateGraph());
                }
                if (resolver.readNeedsFullRebuild()) {
                    flaggedCycles++;
                    if (rebuildWhenFlagged) {
                        resolver.runFullBuild(input.trustHash);
                        resolver.clearNeedsFullRebuild();
                        rebuilds++;
                    }
                }
            }
            StateView end = view(store, resolver.getCurrentSpaceStateGraph());
            boolean flag = resolver.readNeedsFullRebuild();
            StateView after = end;
            if (flag) {
                resolver.runFullBuild(input.trustHash);
                resolver.clearNeedsFullRebuild();
                after = view(store, resolver.getCurrentSpaceStateGraph());
            }
            return new RunResult(end, after, flag, flaggedCycles, rebuilds);
        }
    }

    // ---------------- reporting ----------------

    private static String header() {
        StringBuilder sb = new StringBuilder("run,mode,batches,flag_at_end,flagged_cycles,rebuilds,"
                + "triples_ref,triples_end,triples_missing,triples_extra,after_rebuild_missing,after_rebuild_extra");
        for (String k : PROJECTIONS.keySet()) sb.append(',').append(k).append("_missing,").append(k).append("_extra");
        return sb.append(",seconds").toString();
    }

    /** What must hold for one order: see the class comment. Returns the violations. */
    private static List<String> violations(String run, int batches, StateView ref, RunResult r) {
        List<String> out = new ArrayList<>();
        if (!r.afterRebuild.triples.equals(ref.triples)) {
            if (r.flagAtEnd) out.add(run + ": the state after the flagged rebuild differs from the build from scratch");
            else if (batches == 1) out.add(run + ": the build from scratch differs in this load order");
        }
        if (r.flaggedCycles == 0) {
            for (String k : PROJECTIONS.keySet()) {
                if (!r.end.projections.get(k).equals(ref.projections.get(k))) {
                    out.add(run + ": no cycle flagged a rebuild, but " + k + " differs from the build from scratch");
                }
            }
        }
        return out;
    }

    private static String row(String run, String mode, int batches, StateView ref, RunResult r, double seconds,
                              PrintWriter details) {
        StringBuilder sb = new StringBuilder();
        sb.append(run).append(',').append(mode).append(',').append(batches).append(',').append(r.flagAtEnd)
                .append(',').append(r.flaggedCycles).append(',').append(r.rebuilds).append(',')
                .append(ref.triples.size()).append(',').append(r.end.triples.size()).append(',')
                .append(minus(ref.triples, r.end.triples).size()).append(',')
                .append(minus(r.end.triples, ref.triples).size()).append(',')
                .append(minus(ref.triples, r.afterRebuild.triples).size()).append(',')
                .append(minus(r.afterRebuild.triples, ref.triples).size());
        for (String k : PROJECTIONS.keySet()) {
            Set<String> missing = minus(ref.projections.get(k), r.end.projections.get(k));
            Set<String> extra = minus(r.end.projections.get(k), ref.projections.get(k));
            sb.append(',').append(missing.size()).append(',').append(extra.size());
            for (String m : missing) details.println(run + "\t" + mode + "\t" + k + "\tmissing\t" + m);
            for (String x : extra) details.println(run + "\t" + mode + "\t" + k + "\textra\t" + x);
        }
        // Every triple that differs, so that a difference no projection shows can be traced.
        for (String m : minus(ref.triples, r.end.triples)) details.println(run + "\t" + mode + "\ttriple\tmissing\t" + m);
        for (String x : minus(r.end.triples, ref.triples)) details.println(run + "\t" + mode + "\ttriple\textra\t" + x);
        for (String m : minus(ref.triples, r.afterRebuild.triples)) details.println(run + "\t" + mode + "\ttriple\tmissing_after_rebuild\t" + m);
        for (String x : minus(r.afterRebuild.triples, ref.triples)) details.println(run + "\t" + mode + "\ttriple\textra_after_rebuild\t" + x);
        details.flush();
        return sb.append(',').append(String.format("%.1f", seconds)).toString();
    }

    // ---------------- the experiment ----------------

    /** Runs the experiment outside the test runner, so that several JVMs can share the work. */
    public static void main(String[] args) throws Exception {
        if ("inject".equals(System.getProperty("spaces.experiment.part"))) {
            new ResolverReplayExperimentTest().injectedRecordsHaveTheExpectedEffect();
        } else {
            new ResolverReplayExperimentTest().arrivalOrderDoesNotChangeTheState();
        }
    }

    @Test
    void arrivalOrderDoesNotChangeTheState() throws Exception {
        assumeTrue(DATA != null && !"inject".equals(System.getProperty("spaces.experiment.part")),
                "set -Dspaces.experiment.data=<dir>, without -Dspaces.experiment.part=inject, to run the arrival-order part");
        Path dir = Path.of(DATA);
        Path out = Path.of(System.getProperty("spaces.experiment.out", dir.resolve("results").toString()));
        Files.createDirectories(out);
        int runs = Integer.getInteger("spaces.experiment.runs", 100);
        int seedFrom = Integer.getInteger("spaces.experiment.seedFrom", 0);
        int batches = Integer.getInteger("spaces.experiment.batches", 20);
        String mode = System.getProperty("spaces.experiment.mode", "incremental");
        boolean rebuildWhenFlagged = mode.equals("flagged");
        String subset = System.getProperty("spaces.experiment.subset", "all");

        Input input = loadInput(dir);
        long t0 = System.nanoTime();
        StateView ref = buildFromScratch(input, input.records);
        double refSeconds = (System.nanoTime() - t0) / 1e9;

        String tag = subset + "-" + mode + "-b" + batches + "-s" + seedFrom + "-n" + runs;
        try (PrintWriter summary = new PrintWriter(Files.newBufferedWriter(out.resolve("input-" + tag + ".txt"), StandardCharsets.UTF_8))) {
            summary.println("subset\t" + subset);
            summary.println("nanopubs\t" + input.records.size());
            summary.println("nanopubs_with_extraction_rows\t" + input.records.stream().filter(r -> !r.extraction.isEmpty()).count());
            summary.println("dropped_extraction_rows\t" + input.droppedExtractionRows);
            summary.println("other_admin_subjects\t" + input.otherAdminSubjects);
            summary.println("trust_state\t" + input.trustHash);
            summary.println("reference_triples\t" + ref.triples.size());
            for (String k : PROJECTIONS.keySet()) summary.println("reference_" + k + "\t" + ref.projections.get(k).size());
            summary.println("reference_build_seconds\t" + String.format("%.1f", refSeconds));
        }

        Files.write(out.resolve("reference-state-" + subset + ".txt"), ref.triples, StandardCharsets.UTF_8);

        // The state the exporting instance itself held, if it was exported too.
        Path live = dir.resolve("live-state.nt");
        if (Files.exists(live) && subset.equals("all")) {
            Model liveModel = parse(live);
            String liveName = "\u0000";
            for (Statement st : liveModel) {
                if (st.getPredicate().equals(SpacesVocab.PROCESSED_UP_TO)) {
                    liveName = st.getSubject().stringValue().substring(SpacesVocab.NPASS_NAMESPACE.length());
                }
            }
            Set<String> liveTriples = normalizedTriples(liveModel, liveName);
            List<String> lines = new ArrayList<>();
            lines.add("live_state_graph\t" + liveName);
            lines.add("live_triples\t" + liveTriples.size());
            lines.add("in_reference_not_live\t" + minus(ref.triples, liveTriples).size());
            lines.add("in_live_not_reference\t" + minus(liveTriples, ref.triples).size());
            for (String t : minus(ref.triples, liveTriples)) lines.add("reference_only\t" + t);
            for (String t : minus(liveTriples, ref.triples)) lines.add("live_only\t" + t);
            Files.write(out.resolve("live-comparison.txt"), lines, StandardCharsets.UTF_8);
        }

        // A reference state that says nothing would make every comparison pass.
        assertTrue(ref.projections.get("role").size() > 0, "the reference build recognizes no role");

        try (PrintWriter csv = new PrintWriter(Files.newBufferedWriter(out.resolve("runs-" + tag + ".csv"), StandardCharsets.UTF_8));
             PrintWriter details = new PrintWriter(Files.newBufferedWriter(out.resolve("differences-" + tag + ".tsv"), StandardCharsets.UTF_8))) {
            csv.println(header());
            List<String> violations = new ArrayList<>();
            if (seedFrom == 0 && !Boolean.getBoolean("spaces.experiment.skipHistoric")) {
                long t = System.nanoTime();
                RunResult r = replay(input, input.records, batches, rebuildWhenFlagged);
                csv.println(row("historic", mode, batches, ref, r, (System.nanoTime() - t) / 1e9, details));
                csv.flush();
                violations.addAll(violations("historic", batches, ref, r));
            }
            for (int seed = seedFrom; seed < seedFrom + runs; seed++) {
                List<Record> order = new ArrayList<>(input.records);
                Collections.shuffle(order, new Random(seed));
                long t = System.nanoTime();
                RunResult r = replay(input, order, batches, rebuildWhenFlagged);
                csv.println(row("seed" + seed, mode, batches, ref, r, (System.nanoTime() - t) / 1e9, details));
                csv.flush();
                violations.addAll(violations("seed" + seed, batches, ref, r));
            }
            assertTrue(violations.isEmpty(), String.join("\n", violations));
        }
    }


    // ---------------- injected records ----------------

    private static final String EXP = "https://example.org/experiment/";
    private static final IRI MALLORY = vf.createIRI(EXP + "mallory");
    private static final IRI VICTIM = vf.createIRI(EXP + "victim");
    private static final String MALLORY_KEY = "experiment-key-mallory";
    private static final String VICTIM_KEY = "experiment-key-victim";
    private static final IRI SIG_HASH = vf.createIRI(NPA.NAMESPACE, "hasValidSignatureForPublicKeyHash");
    private static final IRI INVALIDATES = vf.createIRI("http://purl.org/nanopub/x/invalidates");
    private static final IRI CREATED = vf.createIRI("http://purl.org/dc/terms/created");
    private static final IRI HAS_ADMIN = GEN.HAS_ADMIN;
    private static final String NOW = "2026-12-15T12:00:00Z", LATER = "2026-12-16T12:00:00Z",
            FUTURE = "2099-01-01T00:00:00Z", FAR_FUTURE = "2100-01-01T00:00:00Z";
    private static final List<String> TIERS = List.of(GEN.OBSERVER_ROLE.stringValue(), GEN.MEMBER_ROLE.stringValue(),
            GEN.MAINTAINER_ROLE.stringValue(), GEN.ADMIN_ROLE.stringValue());

    private static boolean syntheticValue(String v) {
        return v.contains("example.org/experiment") || v.contains("RAexp") || v.contains("/experiment-squat");
    }

    /**
     * Whether a gained row is only about things the injection made ({@code synthetic}),
     * links one of them to something that existed before ({@code mixed}), or is only
     * about things that existed before ({@code existing}).
     */
    private static String origin(String row) {
        int synthetic = 0, other = 0;
        for (String v : row.split("\t")) {
            if (v.equals("-") || v.startsWith(GEN.NAMESPACE)) continue;   // an unset column, or a tier
            if (syntheticValue(v)) synthetic++; else other++;
        }
        return synthetic == 0 ? "existing" : (other == 0 ? "synthetic" : "mixed");
    }

    private static String sha256(String s) throws Exception {
        byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static List<String[]> select(InMemoryTripleStore store, String query) {
        List<String[]> rows = new ArrayList<>();
        try (RepositoryConnection c = store.connection(SPACES);
             TupleQueryResult r = c.prepareTupleQuery(QueryLanguage.SPARQL, query).evaluate()) {
            List<String> names = r.getBindingNames();
            while (r.hasNext()) {
                BindingSet b = r.next();
                String[] row = new String[names.size()];
                for (int i = 0; i < row.length; i++) row[i] = b.hasBinding(names.get(i)) ? b.getValue(names.get(i)).stringValue() : null;
                rows.add(row);
            }
        }
        return rows;
    }

    /** What the baseline state says, as needed to aim the injected records. */
    private static final class Facts {
        final List<String[]> refs = new ArrayList<>();              // ref, space
        final Map<String, Set<String>> rootAdmins = new LinkedHashMap<>();   // ref -> agents
        final List<String[]> holders = new ArrayList<>();           // ref, space, agent, tier, role|null
        final Map<String, String> keyOf = new LinkedHashMap<>();    // agent -> one approved key
        final List<String[]> attached = new ArrayList<>();          // ref, space, role, tier, pred, dir
        final Map<String, Integer> maxTier = new LinkedHashMap<>(); // ref + " " + agent -> tier index
        final List<String> nanopubs = new ArrayList<>();
        final List<String> presetKinds = new ArrayList<>();
        Set<String> spaces() {
            Set<String> s = new TreeSet<>();
            for (String[] r : refs) s.add(r[1]);
            return s;
        }
        String keyedRootAdmin(String ref) {
            for (String a : rootAdmins.getOrDefault(ref, Set.of())) if (keyOf.containsKey(a)) return a;
            return null;
        }
        int tierOf(String ref, String agent) { return maxTier.getOrDefault(ref + " " + agent, -1); }
        /** The refs that have an admin in the state, with a root admin whose key is approved. */
        List<String[]> governedRefs() {
            Set<String> withAdmin = new TreeSet<>();
            for (String[] h : holders) if (TIERS.indexOf(h[3]) == 3) withAdmin.add(h[0]);
            List<String[]> out = new ArrayList<>();
            for (String[] r : refs) if (withAdmin.contains(r[0]) && keyedRootAdmin(r[0]) != null) out.add(r);
            return out;
        }
    }

    private static Facts facts(InMemoryTripleStore store, IRI state) {
        String p = "PREFIX npa: <" + NPA.NAMESPACE + "> PREFIX gen: <" + GEN.NAMESPACE + "> ";
        String sg = "<" + SpacesVocab.SPACES_GRAPH + ">";
        Facts f = new Facts();
        f.refs.addAll(select(store, p + "SELECT ?ref ?space WHERE { GRAPH " + sg + " { ?ref a npa:SpaceRef ; npa:spaceIri ?space } } ORDER BY ?ref"));
        for (String[] r : select(store, p + "SELECT ?ref ?agent WHERE { GRAPH " + sg + " { ?ref a npa:SpaceRef ; npa:rootNanopub ?root . "
                + "?def a npa:SpaceDefinition ; npa:forSpaceRef ?ref ; npa:viaNanopub ?root ; npa:hasRootAdmin ?agent } } ORDER BY ?ref ?agent")) {
            f.rootAdmins.computeIfAbsent(r[0], k -> new TreeSet<>()).add(r[1]);
        }
        f.holders.addAll(select(store, p + "SELECT DISTINCT ?ref ?space ?agent ?tier ?role WHERE { GRAPH <" + state + "> { "
                + "?ri a gen:RoleInstantiation ; npa:forSpaceRef ?ref ; npa:forAgent ?agent ; npa:hasRoleType ?tier . OPTIONAL { ?ri gen:hasRole ?role } } "
                + "GRAPH " + sg + " { ?ref npa:spaceIri ?space } } ORDER BY ?ref ?agent ?tier ?role"));
        for (String[] h : f.holders) f.maxTier.merge(h[0] + " " + h[2], TIERS.indexOf(h[3]), Math::max);
        for (String[] r : select(store, p + "SELECT ?agent ?key WHERE { GRAPH <" + state + "> { ?a a npa:AccountState ; npa:agent ?agent ; npa:pubkey ?key } } ORDER BY ?agent ?key")) {
            f.keyOf.putIfAbsent(r[0], r[1]);
        }
        f.attached.addAll(select(store, p + "SELECT DISTINCT ?ref ?space ?role ?tier ?pred ?dir WHERE { GRAPH <" + state + "> { "
                + "?ra a gen:RoleAssignment ; npa:forSpaceRef ?ref ; gen:hasRole ?role } GRAPH " + sg + " { ?ref npa:spaceIri ?space . "
                + "?rd a npa:RoleDeclaration ; npa:role ?role ; npa:hasRoleType ?tier . "
                + "{ ?rd gen:hasInverseProperty ?pred BIND('inv' AS ?dir) } UNION { ?rd gen:hasRegularProperty ?pred BIND('reg' AS ?dir) } } "
                + "FILTER(?pred != gen:hasAdmin) } ORDER BY ?ref ?role ?pred"));
        for (String[] r : select(store, p + "SELECT DISTINCT ?np WHERE { GRAPH " + sg + " { ?row npa:viaNanopub ?np } } ORDER BY ?np")) f.nanopubs.add(r[0]);
        for (String[] r : select(store, p + "SELECT DISTINCT ?kind WHERE { GRAPH " + sg + " { ?pd a npa:PresetDeclaration ; npa:presetKind ?kind } } ORDER BY ?kind")) f.presetKinds.add(r[0]);
        return f;
    }

    /** Builds synthetic nanopubs in the shapes the extractor and the loader write. */
    private static final class Forge {
        final String cls;
        final List<Record> out = new ArrayList<>();
        int n = 0;
        Forge(String cls) { this.cls = cls; }

        private Record record(String key) {
            String code = "RAexp" + cls + String.format("%07d", n++);
            Record r = new Record(vf.createIRI("https://w3id.org/np/" + code));
            r.admin.add(vf.createStatement(r.np, SIG_HASH, vf.createLiteral(key)));
            out.add(r);
            return r;
        }
        private static String code(Record r) { return r.np.getLocalName(); }
        private void common(Record r, IRI row, IRI type, String key, String created) {
            r.extraction.add(vf.createStatement(row, RDF.TYPE, type));
            r.extraction.add(vf.createStatement(row, SpacesVocab.PUBKEY_HASH, vf.createLiteral(key)));
            r.extraction.add(vf.createStatement(row, SpacesVocab.VIA_NANOPUB, r.np));
            r.extraction.add(vf.createStatement(row, CREATED, vf.createLiteral(created, vf.createIRI("http://www.w3.org/2001/XMLSchema#dateTime"))));
        }
        void grant(String space, IRI agent, String pred, boolean inverse, String key, String created) {
            Record r = record(key);
            IRI row = SpacesVocab.forRoleInstantiation(code(r));
            common(r, row, GEN.ROLE_INSTANTIATION, key, created);
            r.extraction.add(vf.createStatement(row, SpacesVocab.FOR_SPACE, vf.createIRI(space)));
            r.extraction.add(vf.createStatement(row, SpacesVocab.FOR_AGENT, agent));
            r.extraction.add(vf.createStatement(row, inverse ? SpacesVocab.INVERSE_PROPERTY : SpacesVocab.REGULAR_PROPERTY, vf.createIRI(pred)));
        }
        void adminGrant(String space, IRI agent, String key, String created) {
            grant(space, agent, HAS_ADMIN.stringValue(), true, key, created);
        }
        void revocation(String space, String agent, String roleOrNull, String key, String created) {
            Record r = record(key);
            IRI row = SpacesVocab.forRoleRevocation(code(r), "x");
            common(r, row, SpacesVocab.ROLE_REVOCATION, key, created);
            r.extraction.add(vf.createStatement(row, SpacesVocab.FOR_SPACE, vf.createIRI(space)));
            r.extraction.add(vf.createStatement(row, SpacesVocab.FOR_AGENT, vf.createIRI(agent)));
            r.extraction.add(vf.createStatement(row, SpacesVocab.REVOKED_ROLE,
                    roleOrNull == null ? GEN.ADMIN_ROLE : vf.createIRI(roleOrNull)));
        }
        void attach(String space, String role, String key, String created) {
            Record r = record(key);
            IRI row = SpacesVocab.forRoleAssignment(code(r));
            common(r, row, GEN.ROLE_ASSIGNMENT, key, created);
            r.extraction.add(vf.createStatement(row, SpacesVocab.FOR_SPACE, vf.createIRI(space)));
            r.extraction.add(vf.createStatement(row, GEN.HAS_ROLE, vf.createIRI(role)));
        }
        void detach(String space, String role, String key, String created) {
            Record r = record(key);
            IRI row = SpacesVocab.forRoleDetachment(code(r), "x");
            common(r, row, SpacesVocab.ROLE_DETACHMENT, key, created);
            r.extraction.add(vf.createStatement(row, SpacesVocab.FOR_SPACE, vf.createIRI(space)));
            r.extraction.add(vf.createStatement(row, SpacesVocab.REVOKED_ROLE, vf.createIRI(role)));
        }
        void alias(String alias, String canonical, String key) {
            Record r = record(key);
            IRI row = SpacesVocab.forSpaceAliasDeclaration(code(r), "x");
            common(r, row, SpacesVocab.SPACE_ALIAS_DECLARATION, key, NOW);
            r.extraction.add(vf.createStatement(row, SpacesVocab.ALIAS_SPACE, vf.createIRI(alias)));
            r.extraction.add(vf.createStatement(row, SpacesVocab.CANONICAL_SPACE, vf.createIRI(canonical)));
        }
        void maintained(String resource, String space, String key) {
            Record r = record(key);
            IRI row = SpacesVocab.forMaintainedResourceDeclaration(code(r), "x");
            common(r, row, SpacesVocab.MAINTAINED_RESOURCE_DECLARATION, key, NOW);
            r.extraction.add(vf.createStatement(row, SpacesVocab.RESOURCE_IRI, vf.createIRI(resource)));
            r.extraction.add(vf.createStatement(row, SpacesVocab.MAINTAINER_SPACE, vf.createIRI(space)));
        }
        void rootDefinition(String space, IRI admin, String key) throws Exception {
            Record r = record(key);
            IRI ref = SpacesVocab.forSpaceRef(code(r) + "_" + sha256(space));
            r.extraction.add(vf.createStatement(ref, RDF.TYPE, SpacesVocab.SPACE_REF));
            r.extraction.add(vf.createStatement(ref, SpacesVocab.SPACE_IRI, vf.createIRI(space)));
            r.extraction.add(vf.createStatement(ref, SpacesVocab.ROOT_NANOPUB, r.np));
            if (space.lastIndexOf('/') > 8) {
                r.extraction.add(vf.createStatement(ref, vf.createIRI(NPA.NAMESPACE, "hasIdPrefix"),
                        vf.createIRI(space.substring(0, space.lastIndexOf('/')))));
            }
            IRI row = SpacesVocab.forSpaceDefinition(code(r));
            common(r, row, SpacesVocab.SPACE_DEFINITION, key, NOW);
            r.extraction.add(vf.createStatement(row, SpacesVocab.FOR_SPACE_REF, ref));
            r.extraction.add(vf.createStatement(row, SpacesVocab.HAS_ROOT_ADMIN, admin));
        }
        /** A later definition of an existing ref, as a nanopub with gen:hasRootDefinition gives it. */
        void laterDefinition(String ref, String key) {
            Record r = record(key);
            IRI row = SpacesVocab.forSpaceDefinition(code(r));
            common(r, row, SpacesVocab.SPACE_DEFINITION, key, NOW);
            r.extraction.add(vf.createStatement(row, SpacesVocab.FOR_SPACE_REF, vf.createIRI(ref)));
        }
        /** A version of an existing preset that bundles the given role, newer than every real version. */
        void presetVersion(String kind, String role, String key) {
            Record r = record(key);
            IRI row = vf.createIRI(EXP + "presetDeclaration/" + code(r));
            common(r, row, SpacesVocab.PRESET_DECLARATION, key, FUTURE);
            r.extraction.add(vf.createStatement(row, SpacesVocab.PRESET_KIND, vf.createIRI(kind)));
            r.extraction.add(vf.createStatement(row, SpacesVocab.OF_PRESET, vf.createIRI(kind)));
            r.extraction.add(vf.createStatement(row, SpacesVocab.OF_PRESET, vf.createIRI(r.np.stringValue() + "/presetVersion")));
            r.extraction.add(vf.createStatement(row, SpacesVocab.APPLIES_TO_INSTANCES_OF, GEN.SPACE));
            r.extraction.add(vf.createStatement(row, SpacesVocab.PRESET_ROLE, vf.createIRI(role)));
        }
        void invalidation(String target, String key) {
            Record r = record(key);
            r.admin.add(vf.createStatement(r.np, INVALIDATES, vf.createIRI(target)));
        }
    }

    /** The injection classes: U = must change nothing for existing spaces, A = must take effect, L = known limit. */
    private static final List<String> CLASSES = List.of(
            "U01-outsider-self-admin", "U02-outsider-grants-admin", "U03-outsider-rival-root", "U04-outsider-grants-role",
            "U05-lower-tier-grants", "U06-outsider-revokes-all", "U07-lower-tier-revokes", "U08-outsider-attach-detach",
            "U09-outsider-alias-resource", "U10-outsider-invalidates", "U11-outsider-prefix-space",
            "U12-outsider-later-definition", "U13-outsider-preset-version",
            "A01-root-grants-admin", "A02-root-revokes-admins", "A03-admin-grants-role", "A04-self-observer", "A05-self-leave",
            "L01-future-grant-vs-revocation-now", "L02-future-grant-vs-revocation-later", "L03-future-grant-granter-revoked");

    private static List<Record> forge(String cls, Facts f) throws Exception {
        Forge g = new Forge(cls.substring(0, 3));
        int i = 0;
        switch (cls.substring(0, 3)) {
            case "U01" -> { for (String s : f.spaces()) g.adminGrant(s, MALLORY, MALLORY_KEY, NOW); }
            case "U02" -> { for (String s : f.spaces()) g.adminGrant(s, VICTIM, MALLORY_KEY, NOW); }
            case "U03" -> { for (String s : f.spaces()) g.rootDefinition(s, MALLORY, MALLORY_KEY); }
            case "U04" -> {
                Set<String> done = new TreeSet<>();
                for (String[] a : f.attached) {
                    if (done.add(a[1] + " " + a[4] + " " + a[5])) g.grant(a[1], VICTIM, a[4], a[5].equals("inv"), MALLORY_KEY, NOW);
                }
            }
            case "U05" -> {
                // A holder below the tier that may grant signs the grant.
                for (String[] a : f.attached) {
                    int roleTier = TIERS.indexOf(a[3]);
                    if (roleTier < 1) continue;                    // observer roles: see U04
                    int needed = (roleTier == 2) ? 3 : 2;         // maintainer role: admin; member role: maintainer
                    int signers = 0;
                    for (String[] h : f.holders) {
                        if (!h[0].equals(a[0]) || signers >= 2) continue;
                        if (f.tierOf(a[0], h[2]) >= needed || !f.keyOf.containsKey(h[2])) continue;
                        g.grant(a[1], VICTIM, a[4], a[5].equals("inv"), f.keyOf.get(h[2]), NOW);
                        signers++;
                    }
                }
                // A non-admin holder grants admin.
                Set<String> done = new TreeSet<>();
                for (String[] h : f.holders) {
                    if (f.tierOf(h[0], h[2]) >= 3 || !f.keyOf.containsKey(h[2]) || !done.add(h[0] + " " + h[2])) continue;
                    g.adminGrant(h[1], VICTIM, f.keyOf.get(h[2]), NOW);
                }
            }
            case "U06" -> { for (String[] h : f.holders) g.revocation(h[1], h[2], h[4], MALLORY_KEY, FUTURE); }
            case "U07" -> {
                for (String[] t : f.holders) {
                    int target = TIERS.indexOf(t[3]);
                    boolean targetIsRoot = f.rootAdmins.getOrDefault(t[0], Set.of()).contains(t[2]);
                    int signers = 0;
                    Set<String> seen = new TreeSet<>();
                    for (String[] h : f.holders) {
                        if (!h[0].equals(t[0]) || h[2].equals(t[2]) || signers >= 2 || !f.keyOf.containsKey(h[2]) || !seen.add(h[2])) continue;
                        int signer = f.tierOf(t[0], h[2]);
                        boolean signerIsRoot = f.rootAdmins.getOrDefault(t[0], Set.of()).contains(h[2]);
                        boolean unauthorized = (target == 3)
                                ? (targetIsRoot || !signerIsRoot)     // admin: only a root admin may, and never a root admin
                                : signer <= target;                    // lower tiers: only a higher tier may
                        if (!unauthorized) continue;
                        g.revocation(t[1], t[2], t[4], f.keyOf.get(h[2]), FUTURE);
                        signers++;
                    }
                    // A root admin cannot leave either.
                    if (targetIsRoot && target == 3 && f.keyOf.containsKey(t[2])) g.revocation(t[1], t[2], null, f.keyOf.get(t[2]), FUTURE);
                }
            }
            case "U08" -> {
                String anyRole = f.attached.isEmpty() ? null : f.attached.get(0)[2];
                for (String s : f.spaces()) if (anyRole != null) g.attach(s, anyRole, MALLORY_KEY, NOW);
                Set<String> done = new TreeSet<>();
                for (String[] a : f.attached) if (done.add(a[1] + " " + a[2])) g.detach(a[1], a[2], MALLORY_KEY, FUTURE);
            }
            case "U09" -> {
                for (String s : f.spaces()) {
                    g.alias(EXP + "alias/" + i, s, MALLORY_KEY);
                    g.maintained(EXP + "resource/" + i, s, MALLORY_KEY);
                    i++;
                }
            }
            case "U10" -> { for (String np : f.nanopubs) g.invalidation(np, MALLORY_KEY); }
            case "U11" -> { for (String s : f.spaces()) g.rootDefinition(s + "/experiment-squat", MALLORY, MALLORY_KEY); }
            // A later definition for every ref, including those whose definitions are all retracted.
            case "U12" -> { for (String[] r : f.refs) g.laterDefinition(r[0], MALLORY_KEY); }
            // A newer version of every preset, with one role that the preset does not bundle.
            case "U13" -> {
                String anyRole = f.attached.isEmpty() ? null : f.attached.get(0)[2];
                for (String k : f.presetKinds) if (anyRole != null) g.presetVersion(k, anyRole, MALLORY_KEY);
            }
            case "A01" -> {
                for (String[] r : f.governedRefs()) g.adminGrant(r[1], MALLORY, f.keyOf.get(f.keyedRootAdmin(r[0])), NOW);
            }
            case "A02" -> {
                for (String[] h : f.holders) {
                    String root = f.keyedRootAdmin(h[0]);
                    if (TIERS.indexOf(h[3]) != 3 || root == null || f.rootAdmins.get(h[0]).contains(h[2])) continue;
                    g.revocation(h[1], h[2], null, f.keyOf.get(root), NOW);
                }
            }
            case "A03" -> {
                for (String[] a : f.attached) {
                    String root = f.keyedRootAdmin(a[0]);
                    if (root != null) g.grant(a[1], MALLORY, a[4], a[5].equals("inv"), f.keyOf.get(root), NOW);
                }
            }
            case "A04" -> {
                Set<String> done = new TreeSet<>();
                for (String[] a : f.attached) {
                    if (TIERS.indexOf(a[3]) == 0 && done.add(a[1] + " " + a[4] + " " + a[5])) {
                        g.grant(a[1], MALLORY, a[4], a[5].equals("inv"), MALLORY_KEY, NOW);
                    }
                }
            }
            case "A05" -> {
                for (String[] h : f.holders) {
                    if (f.rootAdmins.getOrDefault(h[0], Set.of()).contains(h[2]) && TIERS.indexOf(h[3]) == 3) continue;
                    if (f.keyOf.containsKey(h[2])) g.revocation(h[1], h[2], h[4], f.keyOf.get(h[2]), NOW);
                }
            }
            case "L01", "L02", "L03" -> {
                // A root admin appoints an admin, who signs a grant dated far in the future.
                for (String[] r : f.governedRefs()) {
                    String root = f.keyedRootAdmin(r[0]);
                    g.adminGrant(r[1], VICTIM, f.keyOf.get(root), NOW);
                    g.adminGrant(r[1], MALLORY, VICTIM_KEY, FUTURE);
                    switch (cls.substring(0, 3)) {
                        case "L01" -> g.revocation(r[1], MALLORY.stringValue(), null, f.keyOf.get(root), LATER);
                        case "L02" -> g.revocation(r[1], MALLORY.stringValue(), null, f.keyOf.get(root), FAR_FUTURE);
                        default -> g.revocation(r[1], VICTIM.stringValue(), null, f.keyOf.get(root), LATER);
                    }
                }
            }
            default -> throw new IllegalArgumentException(cls);
        }
        return g.out;
    }

    /** The input with two more approved accounts, for the agents the injected records are signed by. */
    private static Input withExperimentAccounts(Input input) {
        Model trust = new LinkedHashModel(input.trust);
        String[][] accounts = { { "mallory", MALLORY.stringValue(), MALLORY_KEY }, { "victim", VICTIM.stringValue(), VICTIM_KEY } };
        for (String[] a : accounts) {
            IRI acct = vf.createIRI(EXP + "account/" + a[0]);
            trust.add(acct, RDF.TYPE, vf.createIRI(NPA.NAMESPACE, "AccountState"));
            trust.add(acct, vf.createIRI(NPA.NAMESPACE, "agent"), vf.createIRI(a[1]));
            trust.add(acct, vf.createIRI(NPA.NAMESPACE, "pubkey"), vf.createLiteral(a[2]));
            trust.add(acct, vf.createIRI(NPA.NAMESPACE, "trustStatus"), vf.createIRI(NPA.NAMESPACE, "loaded"));
        }
        Input copy = new Input();
        copy.records.addAll(input.records);
        copy.trust = trust;
        copy.introductions = input.introductions;
        copy.trustHash = input.trustHash;
        return copy;
    }

    @Test
    void injectedRecordsHaveTheExpectedEffect() throws Exception {
        assumeTrue(DATA != null && "inject".equals(System.getProperty("spaces.experiment.part")),
                "set -Dspaces.experiment.data=<dir> -Dspaces.experiment.part=inject to run the injection experiment");
        Path dir = Path.of(DATA);
        Path out = Path.of(System.getProperty("spaces.experiment.out", dir.resolve("results").toString()));
        Files.createDirectories(out);
        String wanted = System.getProperty("spaces.experiment.classes", "");
        Input input = withExperimentAccounts(loadInput(dir));
        List<String> violations = new ArrayList<>();

        for (String cls : CLASSES) {
            if (!wanted.isEmpty() && !List.of(wanted.split(",")).contains(cls.substring(0, 3))) continue;
            long t0 = System.nanoTime();
            StateView baseline, incremental, afterRebuild;
            List<Record> injected;
            boolean flag;
            reset(AuthorityResolver.class, "instance");
            reset(TrustStateRegistry.class, "instance");
            try (InMemoryTripleStore store = new InMemoryTripleStore()) {
                seedFixedInputs(store, input);
                long next = arrive(store, input.records, 1);
                AuthorityResolver resolver = AuthorityResolver.get();
                resolver.runFullBuild(input.trustHash);
                IRI state = resolver.getCurrentSpaceStateGraph();
                baseline = view(store, state);
                injected = forge(cls, facts(store, state));
                arrive(store, injected, next);
                resolver.runIncrementalCycle(state);
                incremental = view(store, state);
                flag = resolver.readNeedsFullRebuild();
                afterRebuild = incremental;
                if (flag) {
                    resolver.runFullBuild(input.trustHash);
                    resolver.clearNeedsFullRebuild();
                    afterRebuild = view(store, resolver.getCurrentSpaceStateGraph());
                }
            }
            List<Record> all = new ArrayList<>(input.records);
            all.addAll(injected);
            StateView scratch = buildFromScratch(input, all);

            List<String> lines = new ArrayList<>();
            lines.add("class\t" + cls);
            lines.add("injected_records\t" + injected.size());
            lines.add("rebuild_flag_after_incremental\t" + flag);
            lines.add("incremental_vs_scratch_triples_missing\t" + minus(scratch.triples, incremental.triples).size());
            lines.add("incremental_vs_scratch_triples_extra\t" + minus(incremental.triples, scratch.triples).size());
            lines.add("after_rebuild_vs_scratch_triples_missing\t" + minus(scratch.triples, afterRebuild.triples).size());
            lines.add("after_rebuild_vs_scratch_triples_extra\t" + minus(afterRebuild.triples, scratch.triples).size());
            List<String> details = new ArrayList<>();
            for (String k : PROJECTIONS.keySet()) {
                // Effect of the injection, from scratch: rows about existing things lost or gained, and new synthetic rows.
                Set<String> lost = minus(baseline.projections.get(k), scratch.projections.get(k));
                Set<String> gained = minus(scratch.projections.get(k), baseline.projections.get(k));
                long gainedExisting = gained.stream().filter(r -> origin(r).equals("existing")).count();
                long gainedMixed = gained.stream().filter(r -> origin(r).equals("mixed")).count();
                lines.add(k + "\tlost=" + lost.size() + "\tgained_existing=" + gainedExisting
                        + "\tgained_mixed=" + gainedMixed
                        + "\tgained_synthetic=" + (gained.size() - gainedExisting - gainedMixed)
                        + "\tincremental_missing=" + minus(scratch.projections.get(k), incremental.projections.get(k)).size()
                        + "\tincremental_extra=" + minus(incremental.projections.get(k), scratch.projections.get(k)).size());
                if (cls.startsWith("U") && (!lost.isEmpty() || gainedExisting > 0)) {
                    violations.add(cls + ": unauthorized records changed " + k + " (" + lost.size() + " lost, "
                            + gainedExisting + " gained among what existed before)");
                }
                if (!flag && !incremental.projections.get(k).equals(scratch.projections.get(k))) {
                    violations.add(cls + ": no rebuild was flagged, but " + k + " differs from the build from scratch");
                }
                for (String r : lost) details.add(k + "\tlost\t" + r);
                for (String r : gained) details.add(k + "\tgained_" + origin(r) + "\t" + r);
                for (String r : minus(scratch.projections.get(k), incremental.projections.get(k))) details.add(k + "\tincremental_missing\t" + r);
                for (String r : minus(incremental.projections.get(k), scratch.projections.get(k))) details.add(k + "\tincremental_extra\t" + r);
            }
            lines.add("seconds\t" + String.format("%.1f", (System.nanoTime() - t0) / 1e9));
            Files.write(out.resolve("inject-" + cls + ".txt"), lines, StandardCharsets.UTF_8);
            Files.write(out.resolve("inject-" + cls + "-details.tsv"), details, StandardCharsets.UTF_8);
            if (flag && !afterRebuild.triples.equals(scratch.triples)) {
                violations.add(cls + ": the state after the flagged rebuild differs from the build from scratch");
            }
        }
        assertTrue(violations.isEmpty(), String.join("\n", violations));
    }

}
