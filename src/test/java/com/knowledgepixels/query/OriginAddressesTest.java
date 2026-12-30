package com.knowledgepixels.query;

import io.vertx.core.Vertx;
import io.vertx.core.http.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class OriginAddressesTest {

    @Test
    void knowsNoAddressBeforeTheFirstLookup() {
        assertFalse(new OriginAddresses("localhost").contains("127.0.0.1"));
    }

    @Test
    void knowsTheAddressesOfTheHostAfterALookup() {
        OriginAddresses addresses = new OriginAddresses("127.0.0.1");
        addresses.refresh();

        assertTrue(addresses.contains("127.0.0.1"));
        assertFalse(addresses.contains("127.0.0.2"));
        assertFalse(addresses.contains("192.0.2.1"));
        assertFalse(addresses.contains("::1"));
    }

    @Test
    void takesOnlyLiteralAddresses() {
        OriginAddresses addresses = new OriginAddresses("127.0.0.1");
        addresses.refresh();

        // A name would have to be looked up, which blocks.
        assertFalse(addresses.contains("localhost"));
        assertFalse(addresses.contains(""));
        assertFalse(addresses.contains(null));
    }

    @Test
    void keepsWhatItKnowsWhenALookupFails() {
        OriginAddresses unknown = new OriginAddresses("no-such-host.invalid");
        unknown.refresh();

        assertFalse(unknown.contains("127.0.0.1"));
    }

    @Test
    void requestFromTheHostCountsUnlessAReverseProxyPassedItOn() throws Exception {
        OriginAddresses addresses = new OriginAddresses("127.0.0.1");
        Vertx vertx = Vertx.vertx();
        try {
            HttpServer server = vertx.createHttpServer()
                    .requestHandler(request -> request.response().end(String.valueOf(addresses.sent(request))))
                    .listen(0, "127.0.0.1").toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
            URI uri = URI.create("http://127.0.0.1:" + server.actualPort() + "/");
            HttpClient client = HttpClient.newHttpClient();
            HttpRequest plain = HttpRequest.newBuilder(uri).GET().build();
            HttpRequest passedOn = HttpRequest.newBuilder(uri).header("X-Forwarded-For", "192.0.2.1").GET().build();

            assertEquals("false", client.send(plain, HttpResponse.BodyHandlers.ofString()).body());
            addresses.refresh();
            assertEquals("true", client.send(plain, HttpResponse.BodyHandlers.ofString()).body());
            assertEquals("false", client.send(passedOn, HttpResponse.BodyHandlers.ofString()).body());
        } finally {
            vertx.close().toCompletionStage().toCompletableFuture().get(10, TimeUnit.SECONDS);
        }
    }

}
