# The RDF4J image of this stack with curl added, and nothing else changed.
#
# The healthcheck in docker-compose.yml needs curl. The RDF4J images have none, and
# the container has no route to the internet to install it at start. Every layer of
# the base image stays as it is, so this is the same RDF4J, Tomcat and Java.
#
# Build and publish, once per base image:
#   docker build -f rdf4j-curl.Dockerfile -t nanopub/rdf4j-workbench:6.0.0-lmdbpool4-curl .
#   docker push nanopub/rdf4j-workbench:6.0.0-lmdbpool4-curl
ARG BASE=nanopub/rdf4j-workbench:6.0.0-lmdbpool4
FROM ${BASE}
USER root
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*
USER tomcat
