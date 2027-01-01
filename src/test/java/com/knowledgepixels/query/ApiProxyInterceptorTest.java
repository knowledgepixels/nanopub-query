package com.knowledgepixels.query;

import io.vertx.core.MultiMap;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpMethod;
import io.vertx.core.http.HttpServer;
import io.vertx.core.http.HttpServerOptions;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.proxy.handler.ProxyHandler;
import io.vertx.httpproxy.HttpProxy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.nanopub.Nanopub;
import org.nanopub.NanopubImpl;
import org.nanopub.extra.server.GetNanopub;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import static java.nio.charset.StandardCharsets.UTF_8;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Runs the /api proxy over HTTP, with a stub server in the place of RDF4J, and checks what
 * reaches the stub and what the caller gets back. Release 1.34.1 answered every API call
 * with 404 and passed all tests there were: none of them sent a request through the proxy.
 */
class ApiProxyInterceptorTest {

    private static final String ARTIFACT_CODE = "RALYGDDqaxlCSDqvtX2QCNnO59f7_haWraFz0rFfZdYtc";
    private static final String API_CALL = "/api/" + ARTIFACT_CODE + "/fer_search";
    private static final String PARAMS = "?query=search%20text&type=https%3A%2F%2Fexample.org%2FType";
    private static final String ORIGIN_ANSWER = "np,label\nhttps://example.org/np1,one\n";

    /**
     * A request as the stub received it.
     */
    private record Received(String method, String uri, String contentType, String accept, String body) {
    }

    private final List<Received> received = new CopyOnWriteArrayList<>();
    private final List<ApiQueryGuard.Admitted> released = new CopyOnWriteArrayList<>();
    private final HttpClient client = HttpClient.newHttpClient();

    private Vertx vertx;
    private HttpServer origin;
    private HttpServer front;

    @BeforeEach
    void setUp() throws Exception {
        // The interceptor runs on a Vert.x thread, where a static mock made on this thread
        // does not apply. GrlcSpec keeps the query nanopublications it has fetched, so
        // fetching this one here, with the mock, is enough for the requests that follow.
        Nanopub np = new NanopubImpl(new File(getClass().getResource("/openapi/fer_search.trig").toURI()));
        try (MockedStatic<GetNanopub> mockedGetNanopub = mockStatic(GetNanopub.class)) {
            mockedGetNanopub.when(() -> GetNanopub.get(any())).thenReturn(np);
            new GrlcSpec(API_CALL, MultiMap.caseInsensitiveMultiMap());
        }

        vertx = Vertx.vertx();
        origin = await(vertx.createHttpServer().requestHandler(req -> req.body().onSuccess(body -> {
            received.add(new Received(req.method().name(), req.uri(), req.getHeader("Content-Type"),
                    req.getHeader("Accept"), body.toString()));
            req.response().putHeader("Content-Type", "text/csv").end(ORIGIN_ANSWER);
        })).listen(0, "localhost"));
    }

    @AfterEach
    void tearDown() throws Exception {
        if (vertx != null) {
            vertx.close().toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
        }
    }

    private static <T> T await(io.vertx.core.Future<T> future) throws Exception {
        return future.toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
    }

    /**
     * Starts the proxy as MainVerticle sets it up: GET requests under /api, with the stub as origin.
     */
    private void startProxy(ApiQueryGuard guard) throws Exception {
        startProxy(guard, null);
    }

    private void startProxy(ApiQueryGuard guard, DirectQueryGuard directGuard) throws Exception {
        HttpProxy proxy = HttpProxy.reverseProxy(vertx.createHttpClient());
        proxy.origin(origin.actualPort(), "localhost");
        proxy.addInterceptor(new ApiProxyInterceptor(guard, directGuard, 60,
                (response, admitted) -> released.add(admitted)));
        Router router = Router.router(vertx);
        router.route().handler(MainVerticle.corsHandler());
        router.route(HttpMethod.GET, "/api/*").handler(ProxyHandler.create(proxy));
        // A request that has its query inside is long; MainVerticle allows as much.
        front = await(vertx.createHttpServer(new HttpServerOptions().setMaxInitialLineLength(65536))
                .requestHandler(router).listen(0, "localhost"));
    }

    /** A guard that allows 2 identical requests, 4 evaluations and that many SERVICE clauses. */
    private static DirectQueryGuard directGuard(int maxServiceClauses) {
        return new DirectQueryGuard(2, 4, maxServiceClauses, 5_000, 60_000, 120_000);
    }

    /** How many SERVICE clauses the test query has. */
    private static int serviceClauses() throws Exception {
        int clauses = RepoProxyInterceptor.countServiceClauses(
                new GrlcSpec(API_CALL, MultiMap.caseInsensitiveMultiMap()).getQueryContent());
        assertTrue(clauses > 0, "The test query is expected to have SERVICE clauses");
        return clauses;
    }

    /**
     * The test query as a caller sends it inside the request. The name it is called by has
     * to be the one the nanopublication in the request gives itself, and nothing else is
     * checked about it, so the caller chooses it.
     */
    private String inlineCall(String artifactCode) throws Exception {
        return inlineCall(artifactCode, trig -> trig);
    }

    /**
     * @param change what the caller changes in the test query before sending it
     */
    private String inlineCall(String artifactCode, java.util.function.UnaryOperator<String> change) throws Exception {
        String trig = change.apply(Files.readString(new File(getClass().getResource("/openapi/fer_search.trig").toURI()).toPath()));
        return "/api/" + artifactCode + "/fer_search.csv" + PARAMS + "&_nanopub_trig="
                + Base64.getUrlEncoder().encodeToString(trig.replace(ARTIFACT_CODE, artifactCode).getBytes(UTF_8));
    }

    private static ApiQueryGuard guardWithoutLimits() {
        return new ApiQueryGuard(0, 0, 60_000, 120_000);
    }

    private HttpResponse<String> get(String pathAndQuery) throws Exception {
        URI uri = URI.create("http://localhost:" + front.actualPort() + pathAndQuery);
        return client.send(HttpRequest.newBuilder(uri).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void answerToARequestFromAnotherOriginAllowsItOnce() throws Exception {
        startProxy(guardWithoutLimits());

        URI uri = URI.create("http://localhost:" + front.actualPort() + API_CALL + ".csv" + PARAMS);
        HttpResponse<String> response = client.send(HttpRequest.newBuilder(uri)
                .header("Origin", "https://example.org").GET().build(), HttpResponse.BodyHandlers.ofString());

        assertEquals(200, response.statusCode());
        // A browser refuses an answer that carries this header twice.
        assertEquals(List.of("*"), response.headers().allValues("Access-Control-Allow-Origin"));
    }

    @Test
    void apiCallIsSentToRdf4jAsAQueryAndItsAnswerComesBack() throws Exception {
        startProxy(guardWithoutLimits());

        HttpResponse<String> response = get(API_CALL + ".csv" + PARAMS);

        assertEquals(200, response.statusCode());
        assertEquals(ORIGIN_ANSWER, response.body());
        assertEquals("*", response.headers().firstValue("Access-Control-Allow-Origin").orElse(null));

        assertEquals(1, received.size());
        Received query = received.get(0);
        assertEquals("POST", query.method());
        assertTrue(query.uri().startsWith("/rdf4j-server/repositories/text"), query.uri());
        assertTrue(query.uri().contains("timeout=60"), query.uri());
        assertEquals("application/sparql-query", query.contentType());
        assertEquals("text/csv", query.accept());
        assertTrue(query.body().contains("<https://example.org/Type>"), query.body());
        assertTrue(query.body().contains("search text"), query.body());

        assertEquals(1, released.size());
        assertTrue(released.get(0).key().startsWith(ARTIFACT_CODE + "/fer_search?"), released.get(0).key());
    }

    @Test
    void extensionChoosesTheResultFormat() throws Exception {
        startProxy(guardWithoutLimits());

        assertEquals(200, get(API_CALL + ".json" + PARAMS).statusCode());
        assertEquals(200, get(API_CALL + ".srx" + PARAMS).statusCode());
        assertEquals(200, get(API_CALL + PARAMS).statusCode());

        assertEquals(3, received.size());
        assertEquals("application/json", received.get(0).accept());
        assertEquals("application/xml", received.get(1).accept());
        for (Received query : received) {
            assertEquals("POST", query.method());
            assertTrue(query.uri().startsWith("/rdf4j-server/repositories/text"), query.uri());
            assertFalse(query.uri().contains(".json") || query.uri().contains(".srx"), query.uri());
        }
    }

    @Test
    void requestThatIsNotAnApiCallIsAnsweredHereAndNotSentOn() throws Exception {
        startProxy(guardWithoutLimits());

        for (String path : new String[]{
                "/api/",
                "/api/not-a-query",
                "/api/x/y/z",
                "/api/..;/other-webapp/",
                "/api/" + ARTIFACT_CODE,
                "/api/" + ARTIFACT_CODE + "/",
                "/api/" + ARTIFACT_CODE + "/fer_search.txt",
                "/api/" + ARTIFACT_CODE + "/fer_search/more",
                "/api/" + ARTIFACT_CODE + "x/fer_search"}) {
            HttpResponse<String> response = get(path);
            assertEquals(404, response.statusCode(), path);
            assertEquals("Not found", response.body(), path);
        }

        assertTrue(received.isEmpty(), received.toString());
        assertTrue(released.isEmpty());
    }

    @Test
    void apiCallWithAValueThatIsNotAnIriIsRefusedAndNotSentOn() throws Exception {
        startProxy(guardWithoutLimits());

        HttpResponse<String> response = get(API_CALL + "?query=search%20text&type=https%3A%2F%2Fexample.org%2Fa%3E%20b");

        assertEquals(400, response.statusCode());
        assertTrue(response.body().startsWith("Bad request: "), response.body());
        assertTrue(received.isEmpty(), received.toString());
        assertTrue(released.isEmpty());
    }

    @Test
    void apiCallTheGuardRefusesIsNotSentOn() throws Exception {
        ApiQueryGuard guard = mock(ApiQueryGuard.class);
        when(guard.admit(anyString(), anyString(), anyString(), anyLong()))
                .thenReturn(new ApiQueryGuard.Refused("too many evaluations of this query", 7));
        startProxy(guard);

        HttpResponse<String> response = get(API_CALL + ".csv" + PARAMS);

        assertEquals(503, response.statusCode());
        assertEquals("7", response.headers().firstValue("Retry-After").orElse(null));
        assertTrue(response.body().contains("too many evaluations of this query"), response.body());
        assertTrue(received.isEmpty(), received.toString());
        assertTrue(released.isEmpty());
    }

    // ---- SERVICE clauses of a published query ----

    @Test
    void publishedQueryWithMoreServiceClausesThanMayRunIsABadRequest() throws Exception {
        int clauses = serviceClauses();
        startProxy(guardWithoutLimits(), directGuard(clauses - 1));

        HttpResponse<String> response = get(API_CALL + ".csv" + PARAMS);

        assertEquals(400, response.statusCode());
        assertTrue(response.body().startsWith("Bad request: the query has " + clauses + " SERVICE clauses"),
                response.body());
        assertTrue(response.headers().firstValue("Retry-After").isEmpty());
        assertTrue(received.isEmpty(), received.toString());
        assertTrue(released.isEmpty());
    }

    @Test
    void publishedQueryIsCountedByItsNameAndNotAsOneSentAsText() throws Exception {
        DirectQueryGuard direct = spy(directGuard(serviceClauses()));
        startProxy(guardWithoutLimits(), direct);

        // Parameter values do not add to the count, whatever they say.
        assertEquals(200, get(API_CALL + ".csv?query=" + "service%20".repeat(50)
                + "&type=https%3A%2F%2Fexample.org%2FType").statusCode());

        assertEquals(1, received.size());
        assertEquals(1, released.size());
        verify(direct, never()).admit(anyString(), anyString(), anyInt(), anyLong());
    }

    // ---- SERVICE clauses for other endpoints ----

    @Test
    void queryWithAServiceClauseForAnotherEndpointIsABadRequest() throws Exception {
        startProxy(guardWithoutLimits(), directGuard(serviceClauses()));
        String own = "service <https://w3id.org/np/l/nanopub-query-1.1/repo/full>";
        String other = "service <https://query.elsewhere.example/repo/full>";

        HttpResponse<String> response = get(inlineCall("RA" + "y".repeat(43), trig -> {
            assertTrue(trig.contains(own), "The test query is expected to have this SERVICE clause");
            return trig.replace(own, other);
        }));

        assertEquals(400, response.statusCode(), response.body());
        assertTrue(response.body().startsWith("Bad request: a SERVICE clause names <https://query.elsewhere.example/repo/full>"),
                response.body());
        assertTrue(received.isEmpty(), received.toString());
        assertTrue(released.isEmpty());
    }

    @Test
    void publishedQueryWithServiceClausesOnThisInstanceIsSentOn() throws Exception {
        startProxy(guardWithoutLimits());
        assertTrue(serviceClauses() > 0);

        assertEquals(200, get(API_CALL + ".csv" + PARAMS).statusCode());

        // Its targets, written out or built in a variable, are the in-cluster address by now.
        assertTrue(received.get(0).body().contains("service <" + GrlcSpec.nanopubQueryInternalUrl + "repo/full>"),
                received.get(0).body());
        assertFalse(received.get(0).body().contains("w3id.org/np/l/nanopub-query-1.1/repo/"), received.get(0).body());
    }

    // ---- a query that comes inside the request ----

    @Test
    void queryInsideTheRequestIsCountedAsOneSentAsText() throws Exception {
        int clauses = serviceClauses();
        DirectQueryGuard direct = spy(directGuard(clauses));
        ApiQueryGuard byName = spy(guardWithoutLimits());
        startProxy(byName, direct);

        // A name that no published query has: it says nothing about the query.
        HttpResponse<String> response = get(inlineCall("RA" + "x".repeat(43)));

        assertEquals(200, response.statusCode(), response.body());
        assertEquals(ORIGIN_ANSWER, response.body());
        assertEquals(1, received.size());
        assertTrue(received.get(0).uri().startsWith("/rdf4j-server/repositories/text"), received.get(0).uri());
        assertTrue(received.get(0).body().contains("search text"), received.get(0).body());
        verify(direct).admit(eq("text"), eq(received.get(0).body()), eq(clauses), anyLong());
        verify(byName, never()).admit(anyString(), anyString(), anyString(), anyLong());
        assertTrue(released.isEmpty());
        // Answered, so it no longer counts.
        long deadline = System.currentTimeMillis() + 10_000;
        while (direct.evaluations(System.currentTimeMillis()) > 0) {
            assertTrue(System.currentTimeMillis() < deadline, "The answered query still counts");
            Thread.sleep(10);
        }
    }

    @Test
    void queryInsideTheRequestThatTheGuardRefusesIsNotSentOn() throws Exception {
        DirectQueryGuard direct = mock(DirectQueryGuard.class);
        when(direct.admit(anyString(), anyString(), anyInt(), anyLong()))
                .thenReturn(new DirectQueryGuard.Refused(503, "too many queries in evaluation", 7));
        startProxy(guardWithoutLimits(), direct);

        HttpResponse<String> response = get(inlineCall(ARTIFACT_CODE));

        assertEquals(503, response.statusCode());
        assertEquals("7", response.headers().firstValue("Retry-After").orElse(null));
        assertTrue(response.body().contains("too many queries in evaluation"), response.body());
        assertTrue(received.isEmpty(), received.toString());
        assertTrue(released.isEmpty());
    }

    @Test
    void queryInsideTheRequestWithTooManyServiceClausesIsABadRequest() throws Exception {
        int clauses = serviceClauses();
        startProxy(guardWithoutLimits(), directGuard(clauses - 1));

        HttpResponse<String> response = get(inlineCall(ARTIFACT_CODE));

        assertEquals(400, response.statusCode());
        assertTrue(response.body().contains(clauses + " SERVICE clauses"), response.body());
        assertTrue(received.isEmpty(), received.toString());
    }

}
