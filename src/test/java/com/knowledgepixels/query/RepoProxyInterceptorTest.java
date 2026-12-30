package com.knowledgepixels.query;

import io.vertx.core.Vertx;
import io.vertx.core.http.HttpMethod;
import io.vertx.core.http.HttpServer;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.proxy.handler.ProxyHandler;
import io.vertx.httpproxy.HttpProxy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Runs the /repo proxy over HTTP, with a stub server in the place of RDF4J, and checks what
 * reaches the stub and what the caller gets back.
 */
class RepoProxyInterceptorTest {

    private static final String INTERNAL = "http://query:9393/repo/";
    private static final String GENERIC = RepoProxyInterceptor.GENERIC_REPO_URL;
    private static final String PUBLIC = "https://query.example.org/repo/";
    private static final String ORIGIN_ANSWER = "s\nhttps://example.org/s1\n";

    private static final String INNER = "{ select ?s where { ?s ?p ?o } limit 1 } }";
    private static final String PLAIN_QUERY = "select * where { ?s ?p ?o } limit 1";

    /**
     * A request as the stub received it.
     */
    private record Received(String method, String uri, String contentType, String contentLength, String body) {

        String queryParam() {
            return param(uri.contains("?") ? uri.substring(uri.indexOf('?') + 1) : "", "query");
        }

    }

    private final List<Received> received = new CopyOnWriteArrayList<>();
    private final HttpClient client = HttpClient.newHttpClient();

    private Vertx vertx;
    private HttpServer origin;
    private HttpServer front;

    @BeforeEach
    void setUp() throws Exception {
        vertx = Vertx.vertx();
        origin = await(vertx.createHttpServer().requestHandler(req -> req.body().onSuccess(body -> {
            received.add(new Received(req.method().name(), req.uri(), req.getHeader("Content-Type"),
                    req.getHeader("Content-Length"), body.toString()));
            req.response().putHeader("Content-Type", "text/csv").end(ORIGIN_ANSWER);
        })).listen(0, "localhost"));

        // The routes as MainVerticle sets them up, with the stub as origin.
        HttpProxy proxy = HttpProxy.reverseProxy(vertx.createHttpClient());
        proxy.origin(origin.actualPort(), "localhost");
        proxy.addInterceptor(interceptor());
        Router router = Router.router(vertx);
        router.route().handler(MainVerticle.corsHandler());
        router.route(HttpMethod.GET, "/repo/*").handler(ProxyHandler.create(proxy));
        router.route(HttpMethod.POST, "/repo/*").handler(ProxyHandler.create(proxy));
        router.route(HttpMethod.HEAD, "/repo/*").handler(ProxyHandler.create(proxy));
        front = await(vertx.createHttpServer().requestHandler(router).listen(0, "localhost"));
    }

    @AfterEach
    void tearDown() throws Exception {
        if (vertx != null) {
            vertx.close().toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
        }
    }

    private static RepoProxyInterceptor interceptor() {
        return new RepoProxyInterceptor(60, INTERNAL, Set.of(GENERIC, PUBLIC));
    }

    private static <T> T await(io.vertx.core.Future<T> future) throws Exception {
        return future.toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String param(String params, String name) {
        for (String p : params.split("&")) {
            if (p.startsWith(name + "=")) {
                return URLDecoder.decode(p.substring(name.length() + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    private static String federated(String serviceUrl) {
        return "select ?s where { service <" + serviceUrl + "meta> " + INNER;
    }

    private URI uri(String pathAndQuery) {
        return URI.create("http://localhost:" + front.actualPort() + pathAndQuery);
    }

    private HttpResponse<String> get(String pathAndQuery) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(pathAndQuery)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String pathAndQuery, String contentType, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(pathAndQuery))
                .header("Content-Type", contentType)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    // ---- cross-origin requests ----

    @Test
    void answerToARequestFromAnotherOriginAllowsItOnce() throws Exception {
        HttpResponse<String> response = client.send(HttpRequest.newBuilder(uri("/repo/full?query=" + enc(PLAIN_QUERY)))
                .header("Origin", "https://example.org").GET().build(), HttpResponse.BodyHandlers.ofString());

        assertEquals(200, response.statusCode());
        // A browser refuses an answer that carries this header twice.
        assertEquals(List.of("*"), response.headers().allValues("Access-Control-Allow-Origin"));
    }

    // ---- which repository a request goes to ----

    @Test
    void queryGoesToTheNamedRepositoryAndItsAnswerComesBack() throws Exception {
        HttpResponse<String> response = get("/repo/full?query=" + enc(PLAIN_QUERY));

        assertEquals(200, response.statusCode());
        assertEquals(ORIGIN_ANSWER, response.body());
        assertEquals("*", response.headers().firstValue("Access-Control-Allow-Origin").orElse(null));

        assertEquals(1, received.size());
        Received query = received.get(0);
        assertEquals("GET", query.method());
        assertEquals("/rdf4j-server/repositories/full?query=" + enc(PLAIN_QUERY) + "&timeout=60", query.uri());
    }

    @Test
    void twoPartPathNamesARepositoryWithAnUnderscore() throws Exception {
        assertEquals(200, get("/repo/type/abc-DEF_123?query=" + enc(PLAIN_QUERY)).statusCode());

        assertTrue(received.get(0).uri().startsWith("/rdf4j-server/repositories/type_abc-DEF_123?"), received.get(0).uri());
    }

    @Test
    void slashesInParametersAreKept() throws Exception {
        assertEquals(200, get("/repo/full?query=" + enc(PLAIN_QUERY) + "&default-graph-uri=https://example.org/a/b").statusCode());

        assertTrue(received.get(0).uri().contains("default-graph-uri=https://example.org/a/b"), received.get(0).uri());
    }

    @Test
    void timeoutOfTheCallerIsKept() throws Exception {
        assertEquals(200, get("/repo/full?timeout=5&query=" + enc(PLAIN_QUERY)).statusCode());

        assertEquals("/rdf4j-server/repositories/full?timeout=5&query=" + enc(PLAIN_QUERY), received.get(0).uri());
    }

    @Test
    void headRequestIsSentOn() throws Exception {
        HttpResponse<Void> response = client.send(HttpRequest.newBuilder(uri("/repo/full?query=" + enc(federated(GENERIC))))
                .method("HEAD", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.discarding());

        assertEquals(200, response.statusCode());
        assertEquals("HEAD", received.get(0).method());
        assertEquals(federated(INTERNAL), received.get(0).queryParam());
    }

    @Test
    void otherPathsAreNotSentOn() throws Exception {
        for (String path : List.of(
                "/repo/full/statements/x",
                "/repo/full/",
                "/repo/full;x",
                "/repo/full/statements;/x",
                "/repo/..;/rdf4j-workbench",
                "/repo/a.b",
                "/repo/full%2Fstatements",
                "/repo//full")) {
            HttpResponse<String> response = get(path + "?query=" + enc(PLAIN_QUERY));
            assertEquals(404, response.statusCode(), path);
        }
        assertTrue(received.isEmpty(), received.toString());
    }

    // ---- only queries ----

    @Test
    void updatesAreNotSentOn() throws Exception {
        String update = "insert data { <https://example.org/s> <https://example.org/p> 1 }";

        assertEquals(405, get("/repo/full?update=" + enc(update)).statusCode());
        assertEquals(405, post("/repo/full?update=" + enc(update), "text/plain", "").statusCode());
        assertEquals(405, post("/repo/full", "application/sparql-update", update).statusCode());
        assertEquals(405, post("/repo/full", "Application/SPARQL-Update; charset=utf-8", update).statusCode());
        assertEquals(405, post("/repo/full", "application/x-www-form-urlencoded", "update=" + enc(update)).statusCode());
        assertEquals(405, post("/repo/full", "application/x-www-form-urlencoded",
                "query=" + enc(PLAIN_QUERY) + "&%75pdate=" + enc(update)).statusCode());

        assertTrue(received.isEmpty(), received.toString());
    }

    // ---- SERVICE clauses that name this instance ----

    @Test
    void serviceOnTheGenericAddressRunsOnThisInstance() throws Exception {
        assertEquals(200, get("/repo/spaces?query=" + enc(federated(GENERIC))).statusCode());

        assertEquals(federated(INTERNAL), received.get(0).queryParam());
        assertTrue(received.get(0).uri().endsWith("&timeout=60"), received.get(0).uri());
    }

    @Test
    void serviceOnThePublicAddressOfThisInstanceRunsOnIt() throws Exception {
        assertEquals(200, get("/repo/spaces?query=" + enc(federated(PUBLIC))).statusCode());

        assertEquals(federated(INTERNAL), received.get(0).queryParam());
    }

    @Test
    void serviceOnAnotherAddressIsLeftAlone() throws Exception {
        String query = federated("https://query.elsewhere.example/repo/");
        String uri = "/repo/spaces?query=" + enc(query);

        assertEquals(200, get(uri).statusCode());

        assertEquals("/rdf4j-server/repositories/spaces?query=" + enc(query) + "&timeout=60", received.get(0).uri());
    }

    @Test
    void otherParametersAndTheirOrderAreKept() throws Exception {
        assertEquals(200, get("/repo/spaces?timeout=60&infer=false&query=" + enc(federated(GENERIC)) + "&x=a%2Fb+c").statusCode());

        String uri = received.get(0).uri();
        assertTrue(uri.startsWith("/rdf4j-server/repositories/spaces?timeout=60&infer=false&query="), uri);
        assertTrue(uri.endsWith("&x=a%2Fb+c"), uri);
        assertEquals(federated(INTERNAL), received.get(0).queryParam());
    }

    @Test
    void formBodyIsRewrittenAndItsLengthIsRight() throws Exception {
        String body = "infer=false&query=" + enc(federated(GENERIC));

        HttpResponse<String> response = post("/repo/spaces", "application/x-www-form-urlencoded", body);

        assertEquals(200, response.statusCode());
        assertEquals(ORIGIN_ANSWER, response.body());
        Received query = received.get(0);
        assertEquals("POST", query.method());
        assertEquals("/rdf4j-server/repositories/spaces?timeout=60", query.uri());
        assertEquals("application/x-www-form-urlencoded", query.contentType());
        assertTrue(query.body().startsWith("infer=false&query="), query.body());
        assertEquals(federated(INTERNAL), param(query.body(), "query"));
        assertEquals(String.valueOf(query.body().getBytes(StandardCharsets.UTF_8).length), query.contentLength());
        assertNotEquals(body.length(), query.body().length());
    }

    @Test
    void directBodyIsRewritten() throws Exception {
        String query = "# naïve comment\n" + federated(GENERIC);

        assertEquals(200, post("/repo/spaces", "application/sparql-query; charset=UTF-8", query).statusCode());

        assertEquals("# naïve comment\n" + federated(INTERNAL), received.get(0).body());
        assertEquals("application/sparql-query; charset=UTF-8", received.get(0).contentType());
    }

    @Test
    void bodyWithoutSuchAServiceArrivesUnchanged() throws Exception {
        String form = "query=" + enc(PLAIN_QUERY) + "&infer=false";

        assertEquals(200, post("/repo/full", "application/x-www-form-urlencoded", form).statusCode());
        assertEquals(200, post("/repo/full", "application/sparql-query", PLAIN_QUERY).statusCode());

        assertEquals(form, received.get(0).body());
        assertEquals(PLAIN_QUERY, received.get(1).body());
    }

    @Test
    void bodyOfAnotherTypeIsPassedOnAsItIs() throws Exception {
        assertEquals(200, post("/repo/full", "text/plain", federated(GENERIC)).statusCode());

        assertEquals(federated(GENERIC), received.get(0).body());
    }

    @Test
    void bodyOverTheLimitIsRefused() throws Exception {
        String large = PLAIN_QUERY + " #" + "x".repeat((int) RepoProxyInterceptor.MAX_BODY_BYTES);

        assertEquals(413, post("/repo/full", "application/sparql-query", large).statusCode());
        // Without a length given up front, so that the limit is met while reading:
        HttpResponse<String> chunked = client.send(HttpRequest.newBuilder(uri("/repo/full"))
                .header("Content-Type", "application/sparql-query")
                .POST(HttpRequest.BodyPublishers.ofInputStream(
                        () -> new java.io.ByteArrayInputStream(large.getBytes(StandardCharsets.UTF_8)))).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(413, chunked.statusCode());

        assertTrue(received.isEmpty(), received.toString());
    }

    // ---- the replacement itself ----

    @Test
    void rewriteServices_acceptsTheWaysAServiceClauseIsWritten() {
        RepoProxyInterceptor i = interceptor();

        assertEquals("SERVICE <" + INTERNAL + "full> {}", i.rewriteServices("SERVICE <" + GENERIC + "full> {}"));
        assertEquals("Service  Silent\n<" + INTERNAL + "type/abc> {}", i.rewriteServices("Service  Silent\n<" + GENERIC + "type/abc> {}"));
        assertEquals("service<" + INTERNAL + "full>{}", i.rewriteServices("service<" + GENERIC + "full>{}"));
        assertEquals("{service <" + INTERNAL + "a> {} service <" + INTERNAL + "b> {}}",
                i.rewriteServices("{service <" + GENERIC + "a> {} service <" + PUBLIC + "b> {}}"));
    }

    @Test
    void rewriteServices_leavesTheAddressAloneOutsideAServiceClause() {
        RepoProxyInterceptor i = interceptor();
        String lookingForIt = "select ?q where { ?q <https://w3id.org/kpxl/grlc/endpoint> <" + GENERIC + "full> }";
        String asText = "select * where { ?q ?p ?e filter(strstarts(str(?e), \"" + GENERIC + "\")) }";
        String otherWord = "select * where { ?microservice <" + GENERIC + "full> ?o }";

        assertEquals(lookingForIt, i.rewriteServices(lookingForIt));
        assertEquals(asText, i.rewriteServices(asText));
        assertEquals(otherWord, i.rewriteServices(otherWord));
    }

    @Test
    void rewriteServices_leavesSimilarAddressesAlone() {
        RepoProxyInterceptor i = interceptor();
        String otherVersion = "service <https://w3id.org/np/l/nanopub-query-1.0/repo/full> {}";
        String otherHost = "service <https://query.example.org.elsewhere.example/repo/full> {}";
        String otherPath = "service <https://query.example.org/api/x> {}";

        assertEquals(otherVersion, i.rewriteServices(otherVersion));
        assertEquals(otherHost, i.rewriteServices(otherHost));
        assertEquals(otherPath, i.rewriteServices(otherPath));
    }

    @Test
    void rewriteServices_doesNothingWhenOnlyTheInternalAddressIsKnown() {
        RepoProxyInterceptor i = new RepoProxyInterceptor(60, INTERNAL, Set.of(INTERNAL));
        String query = "service <" + INTERNAL + "full> {}";

        assertEquals(query, i.rewriteServices(query));
        assertNull(i.rewriteServices(null));
    }

    @Test
    void rewriteQueryParam_leavesBrokenEncodingAsItIs() {
        RepoProxyInterceptor i = interceptor();

        assertEquals("query=%zz&x=1", i.rewriteQueryParam("query=%zz&x=1"));
        assertEquals("", i.rewriteQueryParam(""));
        assertEquals("query", i.rewriteQueryParam("query"));
    }

}
