package com.knowledgepixels.query;

import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpMethod;
import io.vertx.core.streams.ReadStream;
import io.vertx.httpproxy.Body;
import io.vertx.httpproxy.ProxyContext;
import io.vertx.httpproxy.ProxyInterceptor;
import io.vertx.httpproxy.ProxyRequest;
import io.vertx.httpproxy.ProxyResponse;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Turns a request under /repo into a SPARQL query on one RDF4J repository, on the proxy
 * whose origin is RDF4J's Tomcat.
 *
 * <p>Three things happen here, on top of passing the request on:
 * <ul>
 *   <li>Only the two forms {@code /repo/<name>} and {@code /repo/<kind>/<id>} are sent on,
 *       as the repositories {@code <name>} and {@code <kind>_<id>}. The origin is Tomcat as
 *       a whole, and Tomcat does not read every path the way this router does, so anything
 *       else is answered here with 404.</li>
 *   <li>Only queries are sent on. A SPARQL update is answered here with 405.</li>
 *   <li>In SERVICE clauses, the addresses under which this instance is known (the
 *       instance-independent one and, if configured, its own public one) are replaced by
 *       the in-cluster address, as {@link GrlcSpec} does for /api queries. A federated
 *       query then runs on this instance, and RDF4J needs no route to anywhere else.</li>
 * </ul>
 */
class RepoProxyInterceptor implements ProxyInterceptor {

    /**
     * The instance-independent address of the repositories of a Nanopub Query instance.
     */
    static final String GENERIC_REPO_URL = "https://w3id.org/np/l/nanopub-query-1.1/repo/";

    /**
     * Largest request body that is read here. Queries are far smaller; RDF4J's own
     * sub-requests for SERVICE clauses, which carry a batch of bindings, are too.
     */
    static final long MAX_BODY_BYTES = 2L * 1024 * 1024;

    private static final Pattern PATH_PATTERN = Pattern.compile("^/repo/([A-Za-z0-9_-]+)(?:/([A-Za-z0-9_-]+))?$");

    private static final String FORM_TYPE = "application/x-www-form-urlencoded";
    private static final String QUERY_TYPE = "application/sparql-query";
    private static final String UPDATE_TYPE = "application/sparql-update";

    private final int queryTimeoutSeconds;
    private final String internalRepoUrl;
    private final Pattern servicePattern;

    /**
     * @param queryTimeoutSeconds the evaluation limit passed on to RDF4J; 0 for none
     * @param internalRepoUrl     the in-cluster address of the repositories, ending in {@code /repo/}
     * @param localRepoUrls       the addresses that stand for this instance, each ending in {@code /repo/}
     */
    RepoProxyInterceptor(int queryTimeoutSeconds, String internalRepoUrl, Set<String> localRepoUrls) {
        this.queryTimeoutSeconds = queryTimeoutSeconds;
        this.internalRepoUrl = internalRepoUrl;
        String alternatives = localRepoUrls.stream()
                .filter(url -> !url.equals(internalRepoUrl))
                .map(Pattern::quote)
                .collect(Collectors.joining("|"));
        // SERVICE, optionally SILENT, then an IRI that starts with one of the addresses.
        this.servicePattern = alternatives.isEmpty() ? null
                : Pattern.compile("(\\b(?i:service)\\s*(?:(?i:silent)\\s*)?<)(?:" + alternatives + ")");
    }

    /**
     * The interceptor for this instance: the instance-independent address and the public
     * address from {@code NANOPUB_QUERY_URL} are both taken to mean this instance.
     *
     * @param queryTimeoutSeconds the evaluation limit passed on to RDF4J; 0 for none
     */
    static RepoProxyInterceptor forThisInstance(int queryTimeoutSeconds) {
        Set<String> local = new LinkedHashSet<>();
        local.add(GENERIC_REPO_URL);
        String publicUrl = GrlcSpec.nanopubQueryUrl;
        if (publicUrl != null && publicUrl.matches("^https?://.+")) {
            local.add(withTrailingSlash(publicUrl) + "repo/");
        }
        return new RepoProxyInterceptor(queryTimeoutSeconds,
                withTrailingSlash(GrlcSpec.nanopubQueryInternalUrl) + "repo/", local);
    }

    private static String withTrailingSlash(String url) {
        return url.endsWith("/") ? url : url + "/";
    }

    @Override
    public Future<ProxyResponse> handleProxyRequest(ProxyContext context) {
        final ProxyRequest req = context.request();
        String uri = req.getURI();
        int queryStart = uri.indexOf('?');
        String path = queryStart < 0 ? uri : uri.substring(0, queryStart);
        String params = queryStart < 0 ? null : uri.substring(queryStart + 1);

        Matcher m = PATH_PATTERN.matcher(path);
        if (!m.matches()) {
            return answer(context, 404, "Not found");
        }
        String repo = m.group(2) == null ? m.group(1) : m.group(1) + "_" + m.group(2);

        String contentType = mediaType(req.headers().get("Content-Type"));
        if (UPDATE_TYPE.equals(contentType) || (params != null && hasParam(params, "update"))) {
            return answer(context, 405, "Only queries are accepted here");
        }

        String target = "/rdf4j-server/repositories/" + repo;
        if (params != null) {
            target += "?" + rewriteQueryParam(params);
        }
        req.setURI(Utils.appendQueryTimeout(target, queryTimeoutSeconds));

        boolean form = FORM_TYPE.equals(contentType);
        if (req.getMethod() != HttpMethod.POST || !(form || QUERY_TYPE.equals(contentType))) {
            return context.sendRequest();
        }
        if (req.getBody().length() > MAX_BODY_BYTES) {
            return answer(context, 413, "Request too large");
        }
        final Charset charset = form ? StandardCharsets.UTF_8 : charset(req.headers().get("Content-Type"));
        return read(req.getBody()).compose(body -> {
            if (body == null) {
                return answer(context, 413, "Request too large");
            }
            String text = body.toString(charset);
            if (form && hasParam(text, "update")) {
                return answer(context, 405, "Only queries are accepted here");
            }
            String rewritten = form ? rewriteQueryParam(text) : rewriteServices(text);
            // The body has been read, so it is set again even if nothing changed.
            req.setBody(Body.body(rewritten.equals(text) ? body : Buffer.buffer(rewritten.getBytes(charset))));
            return context.sendRequest();
        });
    }

    @Override
    public Future<Void> handleProxyResponse(ProxyContext context) {
        ProxyResponse resp = context.response();
        resp.putHeader("Access-Control-Allow-Origin", "*");
        resp.putHeader("Access-Control-Allow-Methods", "POST, GET, OPTIONS");
        return ProxyInterceptor.super.handleProxyResponse(context);
    }

    /**
     * Replaces, in the SERVICE clauses of a query, the addresses that stand for this
     * instance by the in-cluster one. The same address anywhere else in the query, such
     * as in a triple pattern that looks for it in the data, is left as it is.
     *
     * @param sparql the query text
     * @return the query text with the SERVICE addresses replaced
     */
    String rewriteServices(String sparql) {
        if (servicePattern == null || sparql == null) {
            return sparql;
        }
        return servicePattern.matcher(sparql).replaceAll(r -> Matcher.quoteReplacement(r.group(1) + internalRepoUrl));
    }

    /**
     * Applies {@link #rewriteServices} to the {@code query} parameter of a URL-encoded
     * parameter string, and leaves every other parameter, and the order, as it is.
     *
     * @param params the parameters, as in a query string or a form body
     * @return the parameters, with the query replaced if it changed
     */
    String rewriteQueryParam(String params) {
        List<String> out = new ArrayList<>();
        boolean changed = false;
        for (String param : params.split("&", -1)) {
            int eq = param.indexOf('=');
            if (eq > 0 && "query".equals(decode(param.substring(0, eq)))) {
                String query = decode(param.substring(eq + 1));
                String rewritten = rewriteServices(query);
                if (query != null && !query.equals(rewritten)) {
                    param = "query=" + URLEncoder.encode(rewritten, StandardCharsets.UTF_8);
                    changed = true;
                }
            }
            out.add(param);
        }
        return changed ? String.join("&", out) : params;
    }

    private static boolean hasParam(String params, String name) {
        for (String param : params.split("&", -1)) {
            int eq = param.indexOf('=');
            if (name.equals(decode(eq < 0 ? param : param.substring(0, eq)))) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return the decoded value, or null if it is not validly encoded
     */
    private static String decode(String encoded) {
        try {
            return URLDecoder.decode(encoded, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String mediaType(String contentType) {
        if (contentType == null) {
            return null;
        }
        return contentType.replaceFirst(";.*$", "").trim().toLowerCase(Locale.ROOT);
    }

    private static Charset charset(String contentType) {
        if (contentType != null) {
            Matcher m = Pattern.compile("(?i);\\s*charset\\s*=\\s*\"?([^\";\\s]+)").matcher(contentType);
            if (m.find()) {
                try {
                    return Charset.forName(m.group(1));
                } catch (IllegalArgumentException ex) {
                    // Not a charset this JVM knows: fall through to the default.
                }
            }
        }
        return StandardCharsets.UTF_8;
    }

    /**
     * Reads a request body to its end.
     *
     * @return the body, or null if it is larger than {@link #MAX_BODY_BYTES}
     */
    private static Future<Buffer> read(Body body) {
        Promise<Buffer> promise = Promise.promise();
        Buffer collected = Buffer.buffer();
        boolean[] tooLarge = {false};
        ReadStream<Buffer> stream = body.stream();
        stream.exceptionHandler(promise::tryFail);
        stream.handler(chunk -> {
            // Past the limit the rest is still read, and dropped, so that the answer
            // goes out on a connection that has no request data left on it.
            if (tooLarge[0] || collected.length() + chunk.length() > MAX_BODY_BYTES) {
                tooLarge[0] = true;
            } else {
                collected.appendBuffer(chunk);
            }
        });
        stream.endHandler(v -> promise.tryComplete(tooLarge[0] ? null : collected));
        stream.resume();
        return promise.future();
    }

    private static Future<ProxyResponse> answer(ProxyContext context, int status, String message) {
        return Future.succeededFuture(context.request()
                .response()
                .setStatusCode(status)
                .putHeader("Content-Type", "text/plain")
                .setBody(Body.body(Buffer.buffer(message))));
    }

}
