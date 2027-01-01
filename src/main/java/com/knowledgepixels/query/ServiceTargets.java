package com.knowledgepixels.query;

import org.eclipse.rdf4j.query.algebra.Service;
import org.eclipse.rdf4j.query.algebra.Var;
import org.eclipse.rdf4j.query.algebra.helpers.AbstractQueryModelVisitor;
import org.eclipse.rdf4j.query.parser.ParsedQuery;
import org.eclipse.rdf4j.query.parser.sparql.SPARQLParser;

import java.util.Collection;

/**
 * Finds the SERVICE clauses of a query that name an endpoint other than this instance.
 *
 * <p>A query on this instance reaches the repositories of this instance and nothing else
 * (issue #63). The deployment sees to that: RDF4J has no route to anywhere else. A query
 * that names another endpoint would then wait for a connection that never comes. It is
 * told so here instead, before it starts.
 *
 * <p>Only a target that is written out in the query is looked at. A target in a variable
 * is known only once the query runs, and is left to RDF4J. So is a query that cannot be
 * parsed here, which RDF4J answers with its own message, and a very long one.
 */
final class ServiceTargets {

    /**
     * Queries longer than this are not looked at. Parsing takes time on the thread that
     * serves all requests, and a published query is a few thousand characters.
     */
    static final int MAX_CHECKED_CHARS = 100_000;

    private ServiceTargets() {
    }

    /**
     * @param sparql        the query text
     * @param localRepoUrls the addresses that stand for the repositories of this instance,
     *                      each ending in {@code /repo/}
     * @return the first endpoint that a SERVICE clause of the query names and that is not
     *         under one of these addresses; null if there is none, or if it cannot be told
     */
    static String firstOutside(String sparql, Collection<String> localRepoUrls) {
        if (sparql == null || sparql.length() > MAX_CHECKED_CHARS
                || RepoProxyInterceptor.countServiceClauses(sparql) == 0) {
            return null;
        }
        ParsedQuery parsed;
        try {
            parsed = new SPARQLParser().parseQuery(sparql, null);
        } catch (Exception | StackOverflowError ex) {
            // Not a query as this parser reads it: RDF4J gets it and says so itself.
            return null;
        }
        String[] found = new String[1];
        parsed.getTupleExpr().visit(new AbstractQueryModelVisitor<RuntimeException>() {
            @Override
            public void meet(Service node) {
                Var target = node.getServiceRef();
                if (found[0] == null && target != null && target.hasValue()) {
                    String endpoint = target.getValue().stringValue();
                    if (localRepoUrls.stream().noneMatch(endpoint::startsWith)) {
                        found[0] = endpoint;
                    }
                }
                // A SERVICE clause may hold another one.
                super.meet(node);
            }
        });
        return found[0];
    }

    /**
     * @param endpoint the endpoint that {@link #firstOutside} found
     * @return what to tell the sender of the query
     */
    static String refusal(String endpoint) {
        String shown = endpoint.length() > 200 ? endpoint.substring(0, 200) + "..." : endpoint;
        return "a SERVICE clause names <" + shown + ">, which is not a repository of this instance. "
                + "A query here reaches only the repositories of this instance, under "
                + RepoProxyInterceptor.GENERIC_REPO_URL;
    }

}
