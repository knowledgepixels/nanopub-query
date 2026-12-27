# Triple store benchmark

Scripts used for [issue #304](https://github.com/knowledgepixels/nanopub-query/issues/304) to compare other triple stores
(Oxigraph, QLever, Apache Jena Fuseki, Virtuoso) with RDF4J on the data of the `full` repository and on real traffic.
The results are summarised in a
[comment on the issue](https://github.com/knowledgepixels/nanopub-query/issues/304#issuecomment-8118941983).

They are kept so that the benchmark can be run again when an engine changes. They are one-off scripts in plain Python 3
without dependencies, not a maintained tool.

## What it measures

The workload is a sample of real `/api` requests whose query touches only the `full` repository, weighted by how often
each query was requested. Each request is sent to every engine as the expanded SPARQL text, and the script records the
status, the time of the first run, the best time of two repeats, and the rows returned.

All files are read from and written to `$BENCH_DIR/export` (default `~/.cache/npq304-bench/export`).

## Steps

1. **Traffic sample.** Export the `Query stats: path=...` log lines of a query instance from Loki, one `query_range`
   response per line, into `query-stats-sample.jsonl`. The run for the issue took 48 windows of 2 minutes, spread over
   24 hours. The file holds real request parameters, so keep it out of the repository.
2. **Published queries.** Download all query texts into `grlc-queries.csv` (columns `q`, `e`, `sparql`):

   ```bash
   H=$(printf '%s' 'https://w3id.org/kpxl/grlc/grlc-query' | sha256sum | cut -d' ' -f1)
   curl -sS -H 'Accept: text/csv' --data-urlencode 'query=prefix grlc: <https://w3id.org/kpxl/grlc/>
   select ?q ?e ?sparql where { ?q grlc:endpoint ?e ; grlc:sparql ?sparql }' \
     "https://query.knowledgepixels.com/repo/type/$H" > "$BENCH_DIR/export/grlc-queries.csv"
   ```

3. **Workload.**

   ```bash
   python3 sample.py             # -> requests.json
   python3 select_full_only.py   # -> requests-full-only.json, and the share of requests a reduced instance could serve
   python3 workload.py           # -> workload.json (up to 15 parameter sets per query, fixed random seed)
   ```

   `workload.py` expands the placeholders the way the `/api` route does, and adds declarations for the prefixes that
   RDF4J accepts without one (`rdf`, `rdfs`, `xsd`, `owl`, `fn`) where the query lacks them.
4. **Data.** Export the `full` repository as N-Quads (`full.nq`) from a copy of the RDF4J data directory, and load it
   into each engine (commands below).
5. **Run.** Start one engine at a time, or give each its own CPU limit, then:

   ```bash
   python3 run.py rdf4j          # also: oxigraph, qlever, fuseki, virtuoso -> result-<engine>.json
   python3 report.py             # summary table, errors, comparison of results and times with RDF4J
   python3 vote.py               # where Virtuoso and RDF4J differ: which side the other engines take
   ```

   `run.py` stops sending a query after two timeouts, or when its first four requests all took over 5 seconds.
   `report.py` counts an answer with status 200 that arrives after 29 seconds as cut off (Oxigraph does this).

## Other scripts

- `diag.py` with `diag1.py`, `diag2.py`, `diag3.py`: time the building blocks of the most requested query
  (`get-uri-references`) on each engine, to see which part is slow. Run as `python3 diag.py diag1.py`; choose the
  engines with `ENGINES=rdf4j,virtuoso`.
- `rerun_tail.py <index>`: runs the workload again from a given request on Oxigraph and merges the results. It was
  needed once, after the server was killed for exceeding its memory limit; the request index it marks is from that run.

## Engines as started for the issue

Each with 2 CPUs, 12 GB and a 30-second query limit, on ports bound to localhost. `$B` is `$BENCH_DIR`.

```bash
# RDF4J (reference), on a copy of the data directory with only the full and empty repositories
docker run -d --name bench-rdf4j --cpus 2 --memory 12g -p 127.0.0.1:18181:8080 \
  -e JAVA_OPTS="-XX:MaxRAMPercentage=50 -XX:+ExitOnOutOfMemoryError" \
  -v $B/rdf4j-data:/var/rdf4j nanopub/rdf4j-workbench:6.0.0-lmdbpool4

# Oxigraph 0.5.14
docker run --rm --cpus 4 --memory 12g --user $(id -u):$(id -g) -v $B/oxigraph:/data -v $B/export:/in:ro \
  ghcr.io/oxigraph/oxigraph:latest load --location /data --file /in/full.nq
docker run -d --name bench-oxigraph --cpus 2 --memory 12g --user $(id -u):$(id -g) -p 127.0.0.1:17878:7878 \
  -v $B/oxigraph:/data ghcr.io/oxigraph/oxigraph:latest \
  serve --location /data --bind 0.0.0.0:7878 --union-default-graph --timeout-s 30

# QLever (needs the input without the ill-typed literals, here full-qlever.nq)
docker run --rm --cpus 4 --memory 16g --user $(id -u):$(id -g) -v $B/qlever:/ix -v $B/export:/in:ro -w /ix \
  --entrypoint bash adfreiburg/qlever:latest -c 'qlever-index -i full -f /in/full-qlever.nq -F nq -p true'
docker run -d --name bench-qlever --cpus 2 --memory 12g --user $(id -u):$(id -g) -p 127.0.0.1:17001:7001 \
  -v $B/qlever:/ix -w /ix --entrypoint bash adfreiburg/qlever:latest \
  -c 'exec qlever-server -i full -p 7001 -m 8G -c 2G -e 1G -s 30s -j 4 -a tok'

# Fuseki 6.4.0 (TDB2), from the Apache Jena and Fuseki archives in $B/jena-dl
docker run --rm --cpus 4 --memory 12g --user $(id -u):$(id -g) -v $B/jena-dl:/dl:ro -v $B/fuseki-db:/db \
  -v $B/export:/in:ro eclipse-temurin:25-jre bash -c 'mkdir -p /tmp/j && cd /tmp/j && \
  tar xzf /dl/apache-jena-6.4.0.tar.gz && apache-jena-6.4.0/bin/tdb2.tdbloader --loc /db/full /in/full.nq'
# $B/fuseki-db/config.ttl declares one service "full" on a tdb2:DatasetTDB2 at /db/full
# with tdb2:unionDefaultGraph true
docker run -d --name bench-fuseki --cpus 2 --memory 12g --user $(id -u):$(id -g) -e JVM_ARGS=-Xmx6g \
  -p 127.0.0.1:13030:3030 -v $B/jena-dl:/dl:ro -v $B/fuseki-db:/db eclipse-temurin:25-jre bash -c \
  'mkdir -p /tmp/f && cd /tmp/f && tar xzf /dl/apache-jena-fuseki-6.4.0.tar.gz && \
  cd apache-jena-fuseki-6.4.0 && exec ./fuseki-server --config=/db/config.ttl'

# Virtuoso open source 7.2.16 (runs as the image's default user)
docker run -d --name bench-virtuoso --cpus 2 --memory 12g -p 127.0.0.1:18890:8890 \
  -e DBA_PASSWORD=<password> -e VIRT_Parameters_NumberOfBuffers=680000 -e VIRT_Parameters_MaxDirtyBuffers=500000 \
  -e "VIRT_Parameters_DirsAllowed=., ../vad, /usr/share/proj, /in" -e VIRT_SPARQL_ResultSetMaxRows=1000000 \
  -e VIRT_SPARQL_MaxQueryCostEstimationTime=0 -e VIRT_SPARQL_MaxQueryExecutionTime=30 \
  -v $B/virtuoso:/database -v $B/export:/in:ro openlink/virtuoso-opensource-7:latest
# then in isql: ld_dir('/in', 'full.nq', 'http://example.org/fallback-graph'); rdf_loader_run();
```

The endpoints these commands give are the ones listed at the top of `run.py`.

## Notes

- The published queries use the canonical endpoint prefix `https://w3id.org/np/l/nanopub-query-1.1/repo/full` in
  `SERVICE` clauses. `run.py` rewrites it to the engine's own address inside the container.
- QLever answers repeats from its result cache, so `report.py` compares its first-run times.
- Results differ between engines in number and date forms and in the order inside concatenated cells. `report.py`
  and `vote.py` normalise these before comparing.
