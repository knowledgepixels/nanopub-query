package com.knowledgepixels.query;

import io.vertx.httpproxy.ProxyContext;
import io.vertx.httpproxy.ProxyResponse;

/**
 * The cross-origin headers on answers that come from RDF4J through a proxy.
 */
final class ProxyCors {

    private static final String ALLOW_ORIGIN = "Access-Control-Allow-Origin";

    private ProxyCors() {
    }

    /**
     * Lets any origin read the answer. A request that names its origin has been answered by
     * {@link MainVerticle#corsHandler()} already, and the header is then left as it is: the
     * proxy adds its headers to those of the response, and a browser refuses an answer that
     * carries this one twice.
     *
     * @param context the proxied request and its answer
     */
    static void allowAnyOrigin(ProxyContext context) {
        ProxyResponse answer = context.response();
        if (context.request().proxiedRequest().response().headers().contains(ALLOW_ORIGIN)) {
            // RDF4J's own value, if it sends one, must not be added either.
            answer.headers().remove(ALLOW_ORIGIN);
        } else {
            answer.putHeader(ALLOW_ORIGIN, "*");
        }
        answer.putHeader("Access-Control-Allow-Methods", "POST, GET, OPTIONS");
    }

}
