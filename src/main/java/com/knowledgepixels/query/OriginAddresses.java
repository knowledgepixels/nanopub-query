package com.knowledgepixels.query;

import io.vertx.core.http.HttpServerRequest;
import io.vertx.core.net.SocketAddress;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Set;

/**
 * Tells the requests that RDF4J sends to this application from all others.
 * <p>
 * RDF4J evaluates the SERVICE clauses of a query by sending requests to the in-cluster
 * address of this application, so they arrive under {@code /repo} like the queries that
 * callers send there. A request is taken to be one of RDF4J's if it comes from an address
 * of the host RDF4J runs on and was not passed on by a reverse proxy. The second condition
 * matters where a reverse proxy runs on the same host as RDF4J.
 * <p>
 * The addresses are looked up by {@link #refresh()}, which blocks and is to be called again
 * from time to time, since a container that is created anew may get another address. Until
 * the first lookup has succeeded no request is taken to be RDF4J's.
 */
class OriginAddresses {

    private final String host;
    private volatile Set<InetAddress> addresses = Set.of();

    /**
     * @param host the name or address of the host RDF4J runs on
     */
    OriginAddresses(String host) {
        this.host = host;
    }

    /**
     * Looks the addresses up. If that fails, the addresses known so far are kept.
     */
    void refresh() {
        try {
            addresses = Set.copyOf(List.of(InetAddress.getAllByName(host)));
        } catch (UnknownHostException ex) {
            // Not resolvable right now, for instance because RDF4J is not up yet.
        }
    }

    /**
     * @param request a request to this application
     * @return whether RDF4J sent it
     */
    boolean sent(HttpServerRequest request) {
        if (request.headers().contains("X-Forwarded-For")) {
            return false;
        }
        SocketAddress remote = request.remoteAddress();
        return remote != null && contains(remote.hostAddress());
    }

    /**
     * @param address an IP address in text form
     * @return whether it is one of the addresses of the host
     */
    boolean contains(String address) {
        if (address == null || !address.matches("[0-9A-Fa-f:.]+(%.*)?")) {
            // Only literal addresses: a name would be looked up, and that blocks.
            return false;
        }
        try {
            InetAddress literal = InetAddress.getByName(address.replaceFirst("%.*$", ""));
            return addresses.contains(literal);
        } catch (UnknownHostException ex) {
            return false;
        }
    }

}
