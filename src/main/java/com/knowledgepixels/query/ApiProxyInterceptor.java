package com.knowledgepixels.query;

import com.knowledgepixels.query.GrlcSpec.InvalidGrlcSpecException;
import io.vertx.core.Future;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpMethod;
import io.vertx.core.http.HttpServerResponse;
import io.vertx.httpproxy.Body;
import io.vertx.httpproxy.ProxyContext;
import io.vertx.httpproxy.ProxyInterceptor;
import io.vertx.httpproxy.ProxyRequest;
import io.vertx.httpproxy.ProxyResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.BiConsumer;

/**
 * Turns a request under /api into a SPARQL query for RDF4J, on the proxy whose origin is
 * RDF4J's Tomcat. A request that is an API call is rewritten and sent on; any other request
 * is answered here and does not reach Tomcat.
 */
class ApiProxyInterceptor implements ProxyInterceptor {

    // Under MainVerticle's name, where these lines were logged before this class was split
    // off: the query statistics dashboard reads them from the log.
    private static final Logger logger = LoggerFactory.getLogger(MainVerticle.class);

    /**
     * The address of the repositories of this instance as an expanded query names them.
     */
    private static final java.util.Set<String> OWN_REPO_URLS = java.util.Set.of(GrlcSpec.nanopubQueryInternalUrl + "repo/");

    private final ApiQueryGuard apiQueryGuard;
    private final DirectQueryGuard directQueryGuard;
    private final int queryTimeoutSeconds;
    private final BiConsumer<HttpServerResponse, ApiQueryGuard.Admitted> releaseWhenDone;

    /**
     * @param apiQueryGuard       decides whether an API call may start
     * @param queryTimeoutSeconds the evaluation limit passed on to RDF4J; 0 for none
     * @param releaseWhenDone     tells the guard when an admitted call has ended
     */
    ApiProxyInterceptor(ApiQueryGuard apiQueryGuard, int queryTimeoutSeconds,
                        BiConsumer<HttpServerResponse, ApiQueryGuard.Admitted> releaseWhenDone) {
        this(apiQueryGuard, null, queryTimeoutSeconds, releaseWhenDone);
    }

    /**
     * @param apiQueryGuard       decides whether a call of a published query may start
     * @param directQueryGuard    decides whether a query that comes inside the request may
     *                            start, and how many SERVICE clauses any query may have; null
     *                            for no such limits
     * @param queryTimeoutSeconds the evaluation limit passed on to RDF4J; 0 for none
     * @param releaseWhenDone     tells the first guard when an admitted call has ended
     */
    ApiProxyInterceptor(ApiQueryGuard apiQueryGuard, DirectQueryGuard directQueryGuard, int queryTimeoutSeconds,
                        BiConsumer<HttpServerResponse, ApiQueryGuard.Admitted> releaseWhenDone) {
        this.directQueryGuard = directQueryGuard;
        this.apiQueryGuard = apiQueryGuard;
        this.queryTimeoutSeconds = queryTimeoutSeconds;
        this.releaseWhenDone = releaseWhenDone;
    }

    @Override
    public Future<ProxyResponse> handleProxyRequest(ProxyContext context) {
        final ProxyRequest req = context.request();
        final String apiPattern = "^/api/(RA[a-zA-Z0-9-_]{43})/([a-zA-Z0-9-_]+)([.]csv|[.]json|[.]srx)?([?].*)?$";
        if (req.getURI().matches(apiPattern)) {
            try {
                req.setMethod(HttpMethod.POST);
                if (req.getURI().matches(".*[.]csv([?].*)?$")) {
                    req.putHeader("Accept", "text/csv");
                    req.setURI(req.getURI().replaceFirst("[.]csv([?].*)?$", "$1"));
                } else if (req.getURI().matches(".*[.]json([?].*)?$")) {
                    req.putHeader("Accept", "application/json");
                    req.setURI(req.getURI().replaceFirst("[.]json([?].*)?$", "$1"));
                } else if (req.getURI().matches(".*[.]srx([?].*)?$")) {
                    req.putHeader("Accept", "application/xml");
                    req.setURI(req.getURI().replaceFirst("[.]srx([?].*)?$", "$1"));
                }
                GrlcSpec grlcSpec = new GrlcSpec(req.getURI(), req.proxiedRequest().params());
                context.set("queryPath", req.getURI().replaceFirst("[?].*$", "").replaceFirst("^/api/", ""));
                String fullUri = req.getURI();
                int qIdx = fullUri.indexOf('?');
                context.set("queryParams", qIdx >= 0 ? fullUri.substring(qIdx + 1) : "");
                context.set("queryStart", System.currentTimeMillis());

                // Variant 1:
                req.putHeader("Content-Type", "application/sparql-query");
                final String sparql = grlcSpec.expandQuery();
                // The addresses that stand for this instance are the in-cluster one by now.
                String outside = ServiceTargets.firstOutside(sparql, OWN_REPO_URLS);
                if (outside != null) {
                    logger.info("Refused API request {}: SERVICE clause for another endpoint",
                            context.get("queryPath", String.class));
                    return Future.succeededFuture(context.request().response()
                            .setStatusCode(400)
                            .putHeader("Content-Type", "text/plain")
                            .setBody(Body.body(Buffer.buffer("Bad request: " + ServiceTargets.refusal(outside) + "."))));
                }
                req.setBody(Body.body(Buffer.buffer(sparql)));
                // Variant 2:
                //req.putHeader("Content-Type", "application/x-www-form-urlencoded");
                //req.setBody(Body.body(Buffer.buffer("query=" + URLEncoder.encode(grlcSpec.getExpandedQueryContent(), Charsets.UTF_8))));

                req.setURI(Utils.appendQueryTimeout(
                        "/rdf4j-server/repositories/" + grlcSpec.getRepoName(), queryTimeoutSeconds));

                String guardKey = context.get("queryPath", String.class) + "?" + context.get("queryParams", String.class);
                if (directQueryGuard != null) {
                    // Counted in the query as published, so that no parameter value adds to it.
                    int clauses = RepoProxyInterceptor.countServiceClauses(grlcSpec.getQueryContent());
                    String inline = req.proxiedRequest().params().get("_nanopub_trig");
                    if (inline != null && !inline.isEmpty()) {
                        // The query comes inside the request. Its caller wrote it and chose the
                        // name it is called by, so it is counted as a query that is sent to a
                        // repository directly, and not by that name.
                        DirectQueryGuard.Admission direct = directQueryGuard.admit(grlcSpec.getRepoName(), sparql,
                                clauses, System.currentTimeMillis());
                        if (direct instanceof DirectQueryGuard.Refused refused) {
                            logger.info("Refused API request with its own query {}: {}",
                                    context.get("queryPath", String.class), refused.reason());
                            return Future.succeededFuture(refusal(context, refused));
                        }
                        directQueryGuard.releaseWhenDone(req.proxiedRequest().response(),
                                (DirectQueryGuard.Admitted) direct);
                        logger.info("Forwarding apix request to /rdf4j-server/repositories/{}", grlcSpec.getRepoName());
                        return ProxyInterceptor.super.handleProxyRequest(context);
                    }
                    DirectQueryGuard.Refused tooMany = directQueryGuard.tooManyServiceClauses(clauses);
                    if (tooMany != null) {
                        logger.info("Refused API request {}: {}", guardKey, tooMany.reason());
                        return Future.succeededFuture(refusal(context, tooMany));
                    }
                }
                ApiQueryGuard.Admission admission = apiQueryGuard.admit(guardKey,
                        context.get("queryPath", String.class), grlcSpec.getRepoName(), System.currentTimeMillis());
                if (admission instanceof ApiQueryGuard.Refused refused) {
                    logger.info("Refused API request {}: {}", guardKey, refused.reason());
                    return Future.succeededFuture(context.request()
                            .response()
                            .setStatusCode(503)
                            .putHeader("Retry-After", String.valueOf(refused.retryAfterSeconds()))
                            .putHeader("Content-Type", "text/plain")
                            .setBody(Body.body(Buffer.buffer("Query not started: " + refused.reason()
                                    + ". Try again in " + refused.retryAfterSeconds() + " s."))));
                }
                releaseWhenDone.accept(req.proxiedRequest().response(), (ApiQueryGuard.Admitted) admission);
                logger.info("Forwarding apix request to /rdf4j-server/repositories/{}", grlcSpec.getRepoName());
            } catch (InvalidGrlcSpecException ex) {
                logger.warn("Bad API request for '{}' with params {}: {}", req.getURI(), req.proxiedRequest().params(), ex.getMessage());
                return Future.succeededFuture(context.request()
                        .response()
                        .setStatusCode(400)
                        .putHeader("Content-Type", "text/plain")
                        .setBody(Body.body(Buffer.buffer("Bad request: " + ex.getMessage()))));
            } catch (Exception ex) {
                logger.error("Unexpected error for API request '{}' with params {}", req.getURI(), req.proxiedRequest().params(), ex);
                return Future.succeededFuture(context.request()
                        .response()
                        .setStatusCode(500)
                        .putHeader("Content-Type", "text/plain")
                        .setBody(Body.body(Buffer.buffer("Unexpected error: " + ex.getMessage()))));
            }
            // The request is now a query for RDF4J: send it there.
            return ProxyInterceptor.super.handleProxyRequest(context);
        }
        // Anything else under /api is not an API call and is not passed on. This proxy's
        // origin is RDF4J's Tomcat as a whole, not one repository, and Tomcat does not
        // read every path the way this router does, so only what the pattern above
        // has recognised goes there.
        return Future.succeededFuture(context.request()
                .response()
                .setStatusCode(404)
                .putHeader("Content-Type", "text/plain")
                .setBody(Body.body(Buffer.buffer("Not found"))));
    }

    private static ProxyResponse refusal(ProxyContext context, DirectQueryGuard.Refused refused) {
        ProxyResponse response = context.request().response()
                .setStatusCode(refused.status())
                .putHeader("Content-Type", "text/plain");
        if (refused.status() == 400) {
            return response.setBody(Body.body(Buffer.buffer("Bad request: " + refused.reason() + ".")));
        }
        return response
                .putHeader("Retry-After", String.valueOf(refused.retryAfterSeconds()))
                .setBody(Body.body(Buffer.buffer("Query not started: " + refused.reason()
                        + ". Try again in " + refused.retryAfterSeconds() + " s.")));
    }

    @Override
    public Future<Void> handleProxyResponse(ProxyContext context) {
        String queryPath = context.get("queryPath", String.class);
        if (queryPath != null) {
            Long start = context.get("queryStart", Long.class);
            long durationMs = start != null ? System.currentTimeMillis() - start : -1;
            int statusCode = context.response().getStatusCode();
            String queryParams = context.get("queryParams", String.class);
            logger.info("Query stats: path={} status={} durationMs={} params={}", queryPath, statusCode, durationMs, queryParams != null ? queryParams : "");
        }
        ProxyCors.allowAnyOrigin(context);
        context.response().putHeader("Content-Disposition", "inline");
        return ProxyInterceptor.super.handleProxyResponse(context);
    }

}
