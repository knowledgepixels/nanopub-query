package com.knowledgepixels.query;

import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpMethod;
import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.http.HttpServerResponse;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Turns a request under /repo into a SPARQL query on one RDF4J repository, on the proxy
 * whose origin is RDF4J's Tomcat.
 *
 * <p>Five things happen here, on top of passing the request on:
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
 *   <li>The evaluation limit of this instance is passed on to RDF4J. A caller may ask for
 *       a shorter one with a {@code timeout} parameter in the address, and never gets a
 *       longer one.</li>
 *   <li>Queries are counted by a {@link DirectQueryGuard}, which refuses them when too
 *       many are in evaluation. RDF4J's own requests for the SERVICE clauses of a query,
 *       which arrive here too, are not counted.</li>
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

    /**
     * The keyword SERVICE, as far as it can be told without parsing the query. A variable,
     * a prefixed name or an IRI that contains the word is not one; the word in a comment
     * or in a string is taken for one, which errs on the side of counting too many.
     */
    private static final Pattern SERVICE_KEYWORD = Pattern.compile("(?i)(?<![\\w?$:/#-])service(?![\\w:-])");

    /** A codepoint escape, which SPARQL allows anywhere in a query, keywords included. */
    private static final Pattern CODEPOINT_ESCAPE = Pattern.compile("\\\\(?:u([0-9A-Fa-f]{4})|U([0-9A-Fa-f]{8}))");

    private static final Logger logger = LoggerFactory.getLogger(RepoProxyInterceptor.class);

    private final int queryTimeoutSeconds;
    private final String internalRepoUrl;
    private final Pattern servicePattern;
    private final DirectQueryGuard guard;
    private final Predicate<HttpServerRequest> sentByOrigin;

    /**
     * @param queryTimeoutSeconds the evaluation limit passed on to RDF4J; 0 for none
     * @param internalRepoUrl     the in-cluster address of the repositories, ending in {@code /repo/}
     * @param localRepoUrls       the addresses that stand for this instance, each ending in {@code /repo/}
     */
    RepoProxyInterceptor(int queryTimeoutSeconds, String internalRepoUrl, Set<String> localRepoUrls) {
        this(queryTimeoutSeconds, internalRepoUrl, localRepoUrls, null, request -> false);
    }

    /**
     * @param queryTimeoutSeconds the evaluation limit passed on to RDF4J; 0 for none
     * @param internalRepoUrl     the in-cluster address of the repositories, ending in {@code /repo/}
     * @param localRepoUrls       the addresses that stand for this instance, each ending in {@code /repo/}
     * @param guard               counts and limits the queries; null for no limits
     * @param sentByOrigin        tells RDF4J's own requests for SERVICE clauses, which the guard
     *                            does not count, from all others
     */
    RepoProxyInterceptor(int queryTimeoutSeconds, String internalRepoUrl, Set<String> localRepoUrls,
                         DirectQueryGuard guard, Predicate<HttpServerRequest> sentByOrigin) {
        this.guard = guard;
        this.sentByOrigin = sentByOrigin;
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
     * @param guard               counts and limits the queries; null for no limits
     * @param sentByOrigin        tells RDF4J's own requests for SERVICE clauses from all others
     */
    static RepoProxyInterceptor forThisInstance(int queryTimeoutSeconds, DirectQueryGuard guard,
                                                Predicate<HttpServerRequest> sentByOrigin) {
        Set<String> local = new LinkedHashSet<>();
        local.add(GENERIC_REPO_URL);
        String publicUrl = GrlcSpec.nanopubQueryUrl;
        if (publicUrl != null && publicUrl.matches("^https?://.+")) {
            local.add(withTrailingSlash(publicUrl) + "repo/");
        }
        return new RepoProxyInterceptor(queryTimeoutSeconds,
                withTrailingSlash(GrlcSpec.nanopubQueryInternalUrl) + "repo/", local, guard, sentByOrigin);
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

        String targetParams = withEvaluationLimit(params == null ? null : rewriteQueryParam(params));
        req.setURI("/rdf4j-server/repositories/" + repo + (targetParams == null ? "" : "?" + targetParams));
        final List<String> queries = new ArrayList<>(params == null ? List.of() : values(params, "query"));

        boolean form = FORM_TYPE.equals(contentType);
        if (req.getMethod() != HttpMethod.POST || !(form || QUERY_TYPE.equals(contentType))) {
            return send(context, repo, queries);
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
            if (form && queryTimeoutSeconds > 0) {
                // The limit is the one in the address. RDF4J reads that one first, and a
                // second one here is taken out so that this does not rest on the order alone.
                rewritten = withoutParam(rewritten, "timeout");
            }
            // The body has been read, so it is set again even if nothing changed.
            req.setBody(Body.body(rewritten.equals(text) ? body : Buffer.buffer(rewritten.getBytes(charset))));
            if (form) {
                queries.addAll(values(text, "query"));
            } else {
                queries.add(text);
            }
            return send(context, repo, queries);
        });
    }

    /**
     * Sends the request on, unless it is a query that the guard refuses.
     *
     * @param queries the query texts of the request; none if it is not a query
     */
    private Future<ProxyResponse> send(ProxyContext context, String repo, List<String> queries) {
        HttpServerRequest request = context.request().proxiedRequest();
        if (guard == null || queries.isEmpty() || sentByOrigin.test(request)) {
            return context.sendRequest();
        }
        String query = String.join("\n", queries);
        DirectQueryGuard.Admission admission = guard.admit(repo, query, countServiceClauses(query),
                System.currentTimeMillis());
        if (admission instanceof DirectQueryGuard.Refused refused) {
            logger.info("Refused query on repository {}: {}", repo, refused.reason());
            if (refused.status() == 400) {
                return answer(context, 400, "Bad request: " + refused.reason() + ".");
            }
            ProxyResponse response = context.request().response()
                    .setStatusCode(refused.status())
                    .putHeader("Retry-After", String.valueOf(refused.retryAfterSeconds()))
                    .putHeader("Content-Type", "text/plain")
                    .setBody(Body.body(Buffer.buffer("Query not started: " + refused.reason()
                            + ". Try again in " + refused.retryAfterSeconds() + " s.")));
            return Future.succeededFuture(response);
        }
        releaseWhenDone(request.response(), (DirectQueryGuard.Admitted) admission);
        return context.sendRequest();
    }

    /**
     * Releases an admitted query once its response has ended or its connection has closed,
     * whichever comes first. A closed connection counts as not completed: the caller
     * (typically the edge, after 10 s) gave up, and RDF4J may still be evaluating the query.
     */
    private void releaseWhenDone(HttpServerResponse response, DirectQueryGuard.Admitted admitted) {
        AtomicBoolean released = new AtomicBoolean(false);
        response.endHandler(v -> {
            if (released.compareAndSet(false, true)) {
                guard.release(admitted, response.getStatusCode() < 500, System.currentTimeMillis());
            }
        });
        response.closeHandler(v -> {
            if (released.compareAndSet(false, true)) {
                guard.release(admitted, false, System.currentTimeMillis());
            }
        });
    }

    /**
     * Counts the SERVICE clauses of a query, without parsing it: every occurrence of the
     * keyword counts, also in a comment or in a string.
     *
     * @param sparql the query text
     * @return the number of SERVICE clauses, or more
     */
    static int countServiceClauses(String sparql) {
        String unescaped = CODEPOINT_ESCAPE.matcher(sparql).replaceAll(r -> {
            int codepoint = Integer.parseInt(r.group(1) != null ? r.group(1) : r.group(2), 16);
            return Character.isValidCodePoint(codepoint)
                    ? Matcher.quoteReplacement(Character.toString(codepoint)) : "";
        });
        int count = 0;
        Matcher m = SERVICE_KEYWORD.matcher(unescaped);
        while (m.find()) {
            count++;
        }
        return count;
    }

    /**
     * Sets the evaluation limit in the parameters of a request: the one of this instance,
     * or a shorter one if the caller asked for it. With no limit on this instance the
     * parameters are left as they are.
     *
     * @param params the parameters as in a query string; null for none
     * @return the parameters with exactly one {@code timeout}; null for none
     */
    String withEvaluationLimit(String params) {
        if (queryTimeoutSeconds <= 0) {
            return params;
        }
        int limit = queryTimeoutSeconds;
        if (params != null) {
            // RDF4J would use the first one, so that is the one the caller asked for.
            List<String> asked = values(params, "timeout");
            if (!asked.isEmpty() && asked.get(0) != null && asked.get(0).matches("[0-9]{1,9}")) {
                int seconds = Integer.parseInt(asked.get(0));
                if (seconds > 0 && seconds < limit) {
                    limit = seconds;
                }
            }
            params = withoutParam(params, "timeout");
        }
        return (params == null || params.isEmpty() ? "" : params + "&") + "timeout=" + limit;
    }

    @Override
    public Future<Void> handleProxyResponse(ProxyContext context) {
        ProxyCors.allowAnyOrigin(context);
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

    /**
     * @return the decoded values of the parameters of that name, in their order; null
     *         stands for a value that is not validly encoded
     */
    private static List<String> values(String params, String name) {
        List<String> values = new ArrayList<>();
        for (String param : params.split("&", -1)) {
            int eq = param.indexOf('=');
            if (eq > 0 && name.equals(decode(param.substring(0, eq)))) {
                values.add(decode(param.substring(eq + 1)));
            }
        }
        return values;
    }

    /**
     * @return the parameters without those of that name, the others in their order
     */
    private static String withoutParam(String params, String name) {
        List<String> out = new ArrayList<>();
        for (String param : params.split("&", -1)) {
            int eq = param.indexOf('=');
            if (!name.equals(decode(eq < 0 ? param : param.substring(0, eq)))) {
                out.add(param);
            }
        }
        return String.join("&", out);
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
