package com.knowledgepixels.query;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ServiceTargetsTest {

    private static final String GENERIC = "https://w3id.org/np/l/nanopub-query-1.1/repo/";
    private static final String INTERNAL = "http://query:9393/repo/";
    private static final String ELSEWHERE = "https://query.elsewhere.example/repo/full";
    private static final Set<String> OWN = Set.of(GENERIC, INTERNAL);

    private static final String INNER = " { select ?s where { ?s ?p ?o } limit 1 } }";

    private static String outside(String sparql) {
        return ServiceTargets.firstOutside(sparql, OWN);
    }

    @Test
    void queryWithoutAServiceClauseNamesNoOtherEndpoint() {
        assertNull(outside("select * where { ?s ?p ?o } limit 1"));
    }

    @Test
    void serviceOnThisInstanceIsNoOtherEndpoint() {
        assertNull(outside("select ?s where { service <" + GENERIC + "meta>" + INNER));
        assertNull(outside("select ?s where { service <" + INTERNAL + "type/abc>" + INNER));
    }

    @Test
    void serviceOnAnotherEndpointIsFound() {
        assertEquals(ELSEWHERE, outside("select ?s where { service <" + ELSEWHERE + ">" + INNER));
    }

    @Test
    void itIsFoundHoweverTheClauseIsWritten() {
        assertEquals(ELSEWHERE, outside("select ?s where { SERVICE SILENT <" + ELSEWHERE + ">" + INNER));
        assertEquals(ELSEWHERE, outside("select ?s where { SeRvIcE\n\t<" + ELSEWHERE + ">" + INNER));
        assertEquals(ELSEWHERE, outside("prefix e: <https://query.elsewhere.example/repo/> "
                + "select ?s where { service e:full" + INNER));
        assertEquals(ELSEWHERE, outside("select ?s where { \\u0073ervice <" + ELSEWHERE + ">" + INNER));
        assertEquals(ELSEWHERE, outside("ask { service <" + ELSEWHERE + "> { ?s ?p ?o } }"));
        assertEquals(ELSEWHERE, outside("construct { ?s ?p ?o } where { service <" + ELSEWHERE + "> { ?s ?p ?o } }"));
    }

    @Test
    void itIsFoundNextToClausesOnThisInstanceAndInsideThem() {
        assertEquals(ELSEWHERE, outside("select ?s where { service <" + GENERIC + "meta> { ?s ?p ?o } "
                + "optional { service <" + ELSEWHERE + "> { ?s ?q ?r } } }"));
        assertEquals(ELSEWHERE, outside("select ?s where { service <" + GENERIC + "meta> { ?s ?p ?o . "
                + "service <" + ELSEWHERE + "> { ?s ?q ?r } } }"));
        assertEquals(ELSEWHERE, outside("select ?s where { { select ?s where { service <" + ELSEWHERE
                + "> { ?s ?q ?r } } } }"));
    }

    @Test
    void addressThatOnlyStartsLikeThisInstanceIsAnotherEndpoint() {
        String lookalike = "https://w3id.org/np/l/nanopub-query-1.1/repository";
        assertEquals(lookalike, outside("select ?s where { service <" + lookalike + ">" + INNER));
        String otherHost = "http://query:93930/repo/full";
        assertEquals(otherHost, outside("select ?s where { service <" + otherHost + ">" + INNER));
    }

    @Test
    void targetInAVariableIsLeftToRdf4j() {
        assertNull(outside("select ?s where { bind(iri(concat(\"" + GENERIC + "type/\", \"abc\")) as ?repo) "
                + "service ?repo" + INNER));
        assertNull(outside("select ?s where { values ?repo { <" + ELSEWHERE + "> } service ?repo" + INNER));
    }

    @Test
    void theWordAloneIsNoClause() {
        assertNull(outside("select ?s where { ?s <https://example.org/service> \"service <" + ELSEWHERE + "> {\" }"));
        assertNull(outside("# service <" + ELSEWHERE + "> { }\nselect ?service where { ?service ?p <" + ELSEWHERE + "> }"));
    }

    @Test
    void queryThatCannotBeParsedIsLeftToRdf4j() {
        assertNull(outside("select ?s where { service <" + ELSEWHERE + "> {"));
        assertNull(outside("this is no query, service or not"));
        assertNull(outside(null));
    }

    @Test
    void veryLongQueryIsNotLookedAt() {
        String query = "select ?s where { service <" + ELSEWHERE + ">" + INNER;
        String padded = query + " #" + "x".repeat(ServiceTargets.MAX_CHECKED_CHARS);

        assertEquals(ELSEWHERE, outside(query));
        assertNull(outside(padded));
    }

    @Test
    void deeplyNestedQueryDoesNoHarm() {
        int depth = 20_000;
        String query = "select ?s where { service <" + ELSEWHERE + "> " + "{".repeat(depth) + " ?s ?p ?o "
                + "}".repeat(depth) + " }";

        assertTrue(query.length() < ServiceTargets.MAX_CHECKED_CHARS);
        assertDoesNotThrow(() -> outside(query));
    }

    @Test
    void refusalNamesTheEndpointAndTheAddressToUse() {
        String message = ServiceTargets.refusal(ELSEWHERE);

        assertTrue(message.contains("<" + ELSEWHERE + ">"), message);
        assertTrue(message.contains(GENERIC), message);
        assertTrue(ServiceTargets.refusal("https://example.org/" + "a".repeat(5000)).length() < 500);
    }

}
