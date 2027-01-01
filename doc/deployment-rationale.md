# Deployment Rationale

Why [docker-compose.yml](../docker-compose.yml) is configured the way it is. Most of these settings were added after a
specific incident, and several look like they could be "simplified" in a way that brings that incident back. Read the
relevant section here before changing one of them.

For how to run an instance, see the [README](../README.md#running-an-instance) and the [operations guide](operations.md).

The fleet instances are deployed from `nanopub-infrastructure/nanopub-query/`, which is the deploy source of truth.
Keep settings in sync with it.

## Ports bound to localhost

Both published ports that carry data are bound to `127.0.0.1`:

- **RDF4J (`127.0.0.1:8081`)**: RDF4J has no authentication, and every repository it serves is writable, including via
  DELETE on the repository URL and via the Workbench UI. Published on all interfaces it is an unauthenticated write
  endpoint on the public IP, which bypasses whatever the reverse proxy restricts. It is reached as
  `http://rdf4j:8080/` from the query container. (Compare the 2026-08-02 Solr wipe on vodex.petapico.org.)
- **Query app (`127.0.0.1:9393`)**: the app has no authentication either. Its `/repo` route sends queries on to RDF4J
  and its `/api` route runs them there, with none of the limits on rate, duration and methods that the reverse proxy
  sets, so it is published for the reverse proxy only.

A host firewall does not help here, since Docker manages its own iptables rules. The metrics port `9394` is
localhost-only as well; see [monitoring](../monitoring/README.md).

## RDF4J version

The default is `nanopub/rdf4j-workbench:6.0.0-lmdbpool4-curl`, which is `6.0.0-lmdbpool4` with curl added (see
[below](#rdf4j-on-a-network-of-its-own)). lmdbpool4 is rdf4j 6.0.0 with the LMDB sail jar replaced by a build of
eclipse-rdf4j/rdf4j#5974 cherry-picked onto the 6.0.0 tag (`8142e783` pooled read transactions, `f493d19` the #6022
`nextId` fix), so every other component is the released 6.0.0. Neither official release is safe for this workload:

- **Stock 6.0.0 corrupts the store.** After a reopen, `nextId` starts too low, so values written after a restart reuse
  IDs that are still in use, and unrelated records end up sharing values (eclipse-rdf4j/rdf4j#6022; eleven corruption
  events in August and September 2026).
- **6.1.0 regressed query planning.** It contains both fixes, but on 2026-09-24 the first space admin grant it
  processed made the `wouldInvalidate` ASK queries of `AuthorityResolver`'s incremental cycle run into their timeout
  on every instance at once. The cycle retries every tick, so RDF4J sat at ~1,100% CPU and the whole fleet, Nanodash
  included, stopped answering. The same queries had run fine on 6.0.0-based builds for 31 earlier admin grants, and
  rolling back to lmdbpool4 cleared it immediately. On one instance the stuck query was started 77 times over 85
  minutes and never finished; on the same store, lmdbpool4 answered it in 10 seconds right after the rollback. Routine
  cycles on 6.1.0 took their usual 2–5 seconds, and a copy of that store opened in a fresh 6.1.0 process answers in 6
  seconds, so the trigger was state inside the long-running 6.1.0 process rather than the data. The cause is not yet
  known. Since then, `AuthorityResolver` only runs a check when the kind of record it looks for is among the new ones,
  and each request it sends carries a server-side time limit, so a repeat would cost one bounded request per tick
  rather than an outage. 6.1.0 stays off the default until the cause is understood.

Known limitation of lmdbpool4: it predates 6.1.0's reserved reader slot, and under a heavy burst it can deadlock
(RDF4J idle at near-zero CPU while every request times out, including the health check; restarting RDF4J clears it).
This was seen once, on a single instance that was carrying the whole fleet's traffic. Move to an official release once
one handles this workload.

The store format is the same in 6.0.0, lmdbpool4 and 6.1.0, so switching between them needs no wipe.

Coming from 5.x is not a plain image swap: 6.x changed the LMDB value-ID layout and refuses to open 5.x stores
("Directory contains data from an older unsupported version of LmdbStore"). Stop the stack, wipe `./data/rdf4j/data`,
and let the query app re-ingest everything from the Registry (a fresh admin repo makes the loader bootstrap from
counter 0). The 6.x image also changed the tomcat uid (101 -> 100); `init.sh` re-chowns the mounted volumes at
startup. The 5.3.x client library in the query app stays compatible (REST protocol 12).

The RDF4J container starts as root so that `init.sh` can re-chown the volumes. `init.sh` drops to the tomcat user
before launching the JVM.

## Query timeout

`RDF4J_QUERY_TIMEOUT_SECONDS` (default 60; 0 disables) is a server-side SPARQL evaluation limit injected into every
`/repo` and `/api` request proxied to RDF4J. The public edge cuts clients at 10 s, but that never stops server-side
evaluation: abandoned heavy queries pile up and can spiral the changeset overlay (2026-08-21 CPU storm). Keep it well
above the edge timeout: aborted evaluations concurrent with writes are a suspected corruption trigger upstream
(rdf4j#5960/#4806), so this is a backstop, not a first-line limit.

## Identical API requests

Because evaluations outlive the edge timeout, a client that retries a query which never finishes within 10 s starts a
new evaluation of up to `RDF4J_QUERY_TIMEOUT_SECONDS` on every attempt, while the earlier ones are still running. On
2026-11-05 one view query, requested a few times a minute, kept 6-9 copies running on every host and used all their
cores; the readers it kept open also stopped RDF4J from writing the `last30d` repo to disk (rdf4j#6070).

`ApiQueryGuard` therefore limits identical `/api` requests (same query, same parameters):

- `NANOPUB_QUERY_MAX_IDENTICAL_IN_FLIGHT` (default 3; 0 = no limit): how many may run at the same time.
- `NANOPUB_QUERY_SLOW_FAILURE_SECONDS` (default 5; 0 = never): when one ends without a complete response (an error
  status, or the client closing the connection) after running at least this long, identical requests are refused until
  its start plus `RDF4J_QUERY_TIMEOUT_SECONDS`, when RDF4J must have stopped evaluating it. Quick failures don't count,
  so a client that cancels the slower instances once one has answered blocks nothing.

Refused requests get a 503 with `Retry-After` at once, which costs RDF4J nothing; Nanodash races all instances and
takes another one's answer. Requests that complete are never affected. The limits apply per instance.

## API requests per query and per repository

Identical requests are not the only way to pile up evaluations. On 2026-12-22 one query (`list-part-view-displays`) was
requested with about 400 different parameter values. Under load each of them passed the edge's 10 s, was retried by
Nanodash, and was sent to every instance; RDF4J kept about 120 evaluations of it running on each host for hours. That
is right at the 128 concurrent readers an LMDB store allows per repository in our RDF4J build: one host's RDF4J
restarted into that traffic and locked up, with every request thread waiting on the `full` repository.

`ApiQueryGuard` therefore also counts the evaluations that RDF4J is or may still be busy with: `/api` requests in
flight, plus requests that ended without a complete response after at least `NANOPUB_QUERY_SLOW_FAILURE_SECONDS`, until
their start plus `RDF4J_QUERY_TIMEOUT_SECONDS`.

- `NANOPUB_QUERY_MAX_PER_QUERY_IN_FLIGHT` (default 16; 0 = no limit): for one query, whatever its parameters. A query
  that keeps failing slowly is held to this many evaluations and leaves the rest of the host to other queries.
- `NANOPUB_QUERY_MAX_PER_REPO_IN_FLIGHT` (default 64; 0 = no limit): on one repository, whatever the query. Half the
  128 readers, so that direct `/repo` requests, `SERVICE` calls and the loaders keep theirs.

Refused requests get the same 503 with `Retry-After`. In normal operation a host has 10 to 20 `/api` requests in
flight, almost all of them done within a second, so neither limit is reached. Queries sent to a repository directly
are counted separately (see [below](#queries-sent-to-a-repository-directly)).

## Queries sent to a repository directly

A query sent to `/repo/<name>` outlives the edge timeout in the same way. The reverse proxy limits the connections of
one client, but each of them is free again after 10 s while its evaluation runs on: a client that keeps sending queries
which never finish in time has six times as many evaluations running as it has connections. `DirectQueryGuard`
therefore counts these queries as well, again as the evaluations that RDF4J is or may still be busy with. They have no
name, so the limits differ from those for `/api`:

- **Identical requests** (same repository, same query text): `NANOPUB_QUERY_MAX_IDENTICAL_IN_FLIGHT` and
  `NANOPUB_QUERY_SLOW_FAILURE_SECONDS`, as for `/api`.
- `NANOPUB_QUERY_MAX_DIRECT_IN_FLIGHT` (default 16; 0 = no limit): all of them together, whatever the repository. This
  is what keeps cores and readers for the `/api` requests. A host normally has a handful in flight.
- `NANOPUB_QUERY_MAX_DIRECT_SERVICE_CLAUSES` (default 40; 0 = no limit): the `SERVICE` clauses of all of them together.
  A `SERVICE` clause that runs on this instance holds a connection of RDF4J's federation pool while it is evaluated,
  and `/api` queries share that pool (see [below](#federation-connection-pool-and-tomcat-threads)), so the default is a
  third of `RDF4J_MAX_CONN_PER_ROUTE`. A query with more clauses than this by itself is answered with 400. The clauses
  are counted without parsing the query, so the word in a comment or a string counts too. The published queries have at
  most 24.

Refused queries get a 503 with `Retry-After`. The limits apply per instance.

Two kinds of `/api` requests come under these limits as well:

- **A query that comes inside the request** (`_nanopub_trig`, which Nanodash uses to try out a query before it is
  published) is counted as a query sent to a repository directly, and not by the limits for `/api`. Its sender wrote
  it, and also chose the name it is called by: that name only has to be the one the nanopublication in the request
  gives itself. So the limits per query and for identical requests, which go by that name, would not hold it.
- **A published query** is counted by its name, as before, but may have no more `SERVICE` clauses than
  `NANOPUB_QUERY_MAX_DIRECT_SERVICE_CLAUSES` either, and gets a 400 if it has. The clauses are counted in the query as
  published, so no parameter value adds to them.

RDF4J's own requests for the `SERVICE` clauses of a query arrive on the same route. They belong to an evaluation that
is counted already, or to an `/api` request, and are not counted again. The app recognizes them by where they come
from: an address of `RDF4J_PROXY_HOST`, looked up again every ten seconds, and no `X-Forwarded-For` header, which a
reverse proxy adds to what it passes on. Where RDF4J and the callers share an address and no reverse proxy is in
between, as on a developer's machine, nothing is counted.

A caller can make the evaluation limit of its query shorter with a `timeout` parameter in the address, and never
longer: the app passes on the smaller of the two.

## Fetching socket timeout

`NANOPUB_QUERY_FETCHING_SOCKET_TIMEOUT` (default 30000 ms) is the client-side socket timeout for the app's own reads
from RDF4J (`Utils.getHttpRequestConfig`). The former 10 s default was too aggressive for a store that is slow rather
than broken: the read raises `QueryInterruptedException`, the loader's generic retry loops treat that as transient, and
the retries add load, which makes the next read slower still. That storm saturated a fleet node on 2026-08-31. A
timeout costs nothing when reads are fast, and reads normally complete in tens of milliseconds.

Keep this in step with the default in `Utils.getHttpRequestConfig`, or the code and the deployment disagree about what
"default" means.

Trade-off: a genuinely hung backend now surfaces 3x slower, and each stuck read holds a pool connection 3x longer.
Acceptable because detection no longer depends on it: `JellyNanopubLoader` logs "Loader wedged" after
`WEDGE_ALERT_THRESHOLD` consecutive failures with no counter movement.

## FORCE_RESYNC

A one-shot repair/resync switch: it re-streams the whole registry at startup. Per-repo `isLoaded` checks skip
everything already present, so without a store wipe this fills holes (missing nanopubs) idempotently. Set it for one
`up -d`, then recreate again without it so later restarts don't re-trigger the sweep.

Only on a wiped or out-of-rotation instance. On a live one the sweep cycles all ~2,800 LMDB repos through the 100-slot
repo cache against live traffic: point-reads hit the client timeout, batches die on retry backoff (~50 nanopubs/min,
ETA days), and the loader state is clobbered meanwhile (status `LOADING_INITIAL`, counter at sweep position), as
measured on 2026-08-21. For a bounded hole of recent nanopubs, rewind the load counter instead (see
[operations](operations.md#a-gap-of-recent-nanopublications)): the update loop re-processes only that window in under a
minute.

## Internal URL for federated queries

`NANOPUB_QUERY_INTERNAL_URL` is the in-cluster base URL used for rewriting SERVICE clauses and query endpoints. It
defaults to `http://query:9393/` (this service); only set it if the app is reachable under a different in-cluster
address. Do not point it at the public URL: federated `/api` traffic would then loop through the public edge and
compete with external clients for the reverse proxy's connection limits (issue #142, incident 2026-07-28).

The rewriting happens in two places:

- **`/api`**: in the text of a published query, the instance-independent address
  `https://w3id.org/np/l/nanopub-query-1.1/repo/` is replaced wherever it occurs, and the query's endpoint has to
  start with it.
- **`/repo`**: in a query sent to a repository directly, the address is replaced in `SERVICE` clauses only, because
  such a query may also look for the address in the data. Here the instance's own public address (`NANOPUB_QUERY_URL`
  plus `repo/`) is replaced as well: Nanodash's link to the query editor puts that address into the query. A
  `SERVICE` clause that reaches its address some other way, through a variable or a prefixed name, is not replaced.

Either way the federated part of a query runs on the instance that received it. For `/repo` this needs the reverse
proxy to send those requests through the app, as [nginx.conf](../nginx.conf) does; sent to RDF4J directly, they arrive
there as written.

A `SERVICE` clause that names any other endpoint is answered with `400` before the query starts, on `/api` and on
`/repo` (issue #63). With [RDF4J on a network of its own](#rdf4j-on-a-network-of-its-own) such a clause could only
wait for a connection that cannot be made; without that network it would send the query's data to an endpoint this
instance knows nothing about. Only a target that is written out in the query is checked. A target in a variable is
known only once the query runs and is left to RDF4J, and so is a query that the app cannot parse or that is longer
than 100,000 characters.

The RDF4J container gets the same variable for the healthcheck's federation probe (see [below](#healthcheck)), so the
probe tests the real federation route. Set it explicitly empty to disable the probe.

## RDF4J on a network of its own

RDF4J evaluates the `SERVICE` clauses of a query itself: it sends an HTTP request to the address the clause names. The
only address it needs for that is the query app's `/repo` route, which the app puts in place of the canonical
`https://w3id.org/np/l/nanopub-query-1.1/repo/` address (see [above](#internal-url-for-federated-queries)). So the
RDF4J container is on the `rdf4j-backend` network only, together with the query app, and that network has no address
translation for outgoing connections (`enable_ip_masquerade: "false"`). From inside it, RDF4J reaches the query app
and nothing beyond the host: not the internet, and not the other containers of the host, which are on other networks.

What follows from that:

- **`SERVICE` clauses have to name this instance**, by the instance-independent address or, on `/repo`, by its own
  public address. A query that names another query instance by its host name no longer runs. Of the published
  queries, the only ones that did so were updated or are obsolete.
- **`internal: true` is not an option.** It would be the stricter setting, but such a network cannot publish a port,
  and RDF4J is reached on `127.0.0.1:8081` from the host, for maintenance and monitoring.
- **The query app needs its default route on the other network** (`gw_priority` on `default`), or it loses its way to
  the registry. That setting needs Docker Engine 28 or later.
- **The image has to contain curl.** The healthcheck needs it, the RDF4J images have none, and `init.sh` can no
  longer install it at start, so it refuses to start without it. `rdf4j-curl.Dockerfile` adds curl to an RDF4J image
  and changes nothing else; build and publish it once per base image.

## Shutdown order and grace periods

An aborted LMDB write is the incomplete-rollback condition behind the value-ID remap corruption of
eclipse-rdf4j/rdf4j#4775: the 2026-08-20 and 2026-08-24 events scrambled metadata across subjects and swallowed
nanopubs outright. Three settings keep shutdowns clean:

- **`depends_on: rdf4j`** on the query service: Compose stops dependents first, so the query app stops before RDF4J,
  and the store never has one of the app's writes in flight when it goes down. `depends_on` also orders startup (RDF4J
  first), which is harmless: the loader already retries while the backend comes up.
- **`stop_grace_period: 150s`** on the query service: Docker's default is 10 s, which SIGKILLs the JVM in the middle of
  whatever it was writing, the very thing the shutdown hook exists to avoid. Kept above
  `NANOPUB_QUERY_SHUTDOWN_QUIESCE_SECONDS` (90 s) so the quiesce can finish and still leave room for closing
  repositories; a full space-state build alone can run ~70 s. Raise both together or neither.
- **`stop_grace_period: 120s`** on RDF4J: a clean Tomcat shutdown has to close thousands of LMDB repos and measured
  ~100 s on kpxl (2026-07-31: kill at 13:55:14, port closed 13:56:54). At 10 s every stop became a SIGKILL, which is
  the hard-kill-mid-write condition implicated in issue #142. Forwarding SIGTERM from `init.sh` is pointless without
  giving the shutdown room to finish.

All of this can be undercut from outside Compose, by the Docker daemon's own stop timeout and by needrestart; see
[operations](operations.md#preparing-the-host-clean-shutdowns).

## Federation connection pool and Tomcat threads

`RDF4J_MAX_CONN_PER_ROUTE` (120), `RDF4J_MAX_CONN_TOTAL` (240) and `RDF4J_TOMCAT_MAX_THREADS` (240).

All SERVICE clauses in `/api` queries are rewritten to this instance's in-cluster URL (`NANOPUB_QUERY_INTERNAL_URL`,
default `http://query:9393/`), so the whole federation load shares a single HttpClient route inside the RDF4J
container. The RDF4J defaults (25 per route, 50 total) saturate under concurrent federated queries, starving every
`/api` call with "Timeout waiting for connection from pool" (incident 2026-07-28).

Correction 2026-08-20: the earlier sizing reasoned about the wrong failure mode, and the 100 -> 60 reduction made the
wedge *more* likely. (The claim that the worker pool is 150 was also wrong: `maxThreads="150"` sits in a
commented-out `<Executor>` block in the image's `server.xml` and is not in effect; the active 8080 connector uses
Tomcat's default 200.)

A thread dump taken on kpxl while genuinely wedged (2026-08-20 05:18Z) shows the real mechanism: a re-entrant deadlock
on this single route, not Tomcat thread starvation. The raw dump is not committed; the load-bearing numbers are
reproduced below.

- `RepositoryFederatedService.select` obtains SERVICE results via
  `SPARQLProtocolSession.getBackgroundTupleQueryResult`, which pins a pooled connection for the entire lifetime of
  result consumption.
- `ServiceQueryEvaluationStep` sits under `JoinIterator.getInstance`, so a SERVICE inside a join fires one request per
  binding. An outer query is therefore mid-iteration over result #1, holding a connection, when it asks the same pool
  for the connection for result #2.
- Snapshot: 60 of 60 connections held by `BackgroundTupleResult` producers blocked in `QueueIteration.put` on a full
  `ArrayBlockingQueue` (their consumers cannot drain), and 28 threads blocked in `acquireEndpoint`. 22 of those 28 were
  get-view-displays (`repositories/type_11daee46...`), which carries 3 nested SERVICE hops.

Nobody can proceed; only `connectionRequestTimeout` (10 s) breaks the cycle, which is why the symptom flaps rather
than staying dead. Crucially, a smaller pool deadlocks at lower concurrency, so "fewer leases are needed before the
route saturates", the old rationale for 60, was backwards.

Threads were never the binding constraint: the same dump had 42 http-nio workers against `maxThreads=400`. That is
also why the maxThreads A/B showed no benefit on its own. Raising the pool is what moves the deadlock threshold, and
the thread headroom is what makes it safe.

The invariant to preserve is still "outer + federated self-calls <= Tomcat workers", so `maxThreads` defaults
alongside a per-route pool of half its value. Change the two together or not at all. `entrypoint/init.sh` applies
`RDF4J_TOMCAT_MAX_THREADS` to the connector.

Second ceiling (2026-08-20, found the hard way): rdf4j 6.0.0 hardcodes LMDB's reader table at 256 slots, and stock
6.0.0 pins one slot per thread (ThreadLocal read txn, freed only on thread death). A 400-thread default therefore
drove stock hosts into intermittent "MDB_READERS_FULL: Environment maxreaders limit reached" on plain queries
(petapico, within a day of the raise). Hosts running the PR#5974 lmdbpool canary pooled their readers and were immune
(kpxl, no errors under the same load). So the default stays below 256 with headroom: 240 threads / 120 per route /
240 total. The default image (lmdbpool4, see [RDF4J version](#rdf4j-version)) includes PR#5974's pooled readers, so this
ceiling no longer applies to it; the defaults are kept until a raise has been measured, and a host may raise all three
in its `.env` (e.g. 400/200/400).

This is mitigation, not a cure: it raises the threshold above realistic concurrency but the circular wait remains
reachable. The fix is removing the nesting (get-view-displays 3 SERVICE hops -> 1, already validated byte-for-byte
identical) plus an upstream report against rdf4j.

## JVM options for RDF4J

- **`-XX:+ExitOnOutOfMemoryError`**: without it, a heap OOM is survivable in the worst possible way. On kpxl
  2026-08-05 the OOM killed the `http-nio-8080-Acceptor` thread (04:17:08) and then the Poller (04:17:30) while the JVM
  stayed alive spinning in GC. With no acceptor, the socket stays bound but nothing ever accepts: the backlog fills,
  the kernel drops SYNs, and every client sees a 10 s connect timeout. The process never exits, so
  `restart: unless-stopped` never fires, and with `RDF4J_HEALTHCHECK_RESTART=off` nothing else intervenes: the
  instance sat wedged for 11 hours while still reporting READY. Exiting on the first OOM turns that permanent outage
  into a ~2 min restart. It also composes with the healthcheck decision rather than fighting it: the JVM only dies when
  it is already unrecoverable, so this does not reintroduce the mid-write kill risk of issue #142 that turning
  restarts off avoided.
- **`-XX:MaxRAMPercentage`** (`RDF4J_MAX_RAM_PERCENTAGE`, default 50): the container has no `mem_limit`, so the JVM
  default of 25% of *host* RAM applied. Pinning it makes the ceiling explicit and independent of the host the stack
  lands on.
- **`-XX:+ExplicitGCInvokesConcurrent`**: when a connection closes with an unfinished read, RDF4J calls `System.gc()`
  up to 10 times so that the read gets cleaned up. By default each call is a full collection that stops the whole
  server. On 2026-12-11 this happened 1 to 2 times per second and took 50 to 87% of the time on three instances. With
  the flag the collection runs mostly in the background. In a test with 6.5 GB of live data and 8 threads doing this,
  other requests waited up to 36 s without the flag and at most 13 ms with it. Don't use `-XX:+DisableExplicitGC`
  instead: the unfinished reads then stay open.
- **No `-XX:+HeapDumpOnOutOfMemoryError`**: a dump can be as big as the heap, and RDF4J only restarts once it is
  written. On 2026-12-11 one took 37 GB and 10 minutes. To get one, switch it on in the running JVM; this lasts until
  the next restart:

  ```
  docker compose exec -u tomcat rdf4j sh -c 'jcmd $(pgrep -x java) VM.set_flag HeapDumpOnOutOfMemoryError true'
  ```

  The dump then goes to `./data/info` on the host (`-XX:HeapDumpPath`), compressed (`-XX:HeapDumpGzipLevel=1`, about a
  third of the size in a test). Check the free space there first.
- **`-XX:+PrintConcurrentLocks`**: makes a SIGQUIT (`kill -3`) thread dump include the "Locked ownable synchronizers"
  block, i.e. which thread *owns* each `java.util.concurrent` lock. Without it a plain `kill -3` shows waiters but not
  holders. On 2026-08-05 a dump showed 171 threads parked on one `SailSourceBranch` ReentrantLock with no way to tell
  who held it, and the image then had no jcmd or jstack, so there was no second way to ask. Zero runtime cost until
  a dump is requested.

## Healthcheck

The RDF4J healthcheck runs two probes:

- **Direct query** against the `full` repo. If it succeeds, the instance is marked as "has been ready"
  (`/var/info/ready`). A restart is only forced when a probe fails *and* this container instance has been seen ready
  before; otherwise Tomcat would be killed mid-deploy during the start period (the default start interval of 5 s is
  well below the WAR deploy time). `init.sh` clears the marker on every container start.
- **Federation route**: SERVICE clauses in `/api` queries loop back through the instance's in-cluster URL, so RDF4J's
  federation HTTP pool can wedge (incident 2026-07-28) while direct queries stay healthy. This probe tests that exact
  route. It uses `NANOPUB_QUERY_INTERNAL_URL` (with trailing slash) and is skipped when that is explicitly set to
  empty.

`restart_tomcat` gives Tomcat up to 60 s to stop gracefully before the `kill -9`: dozens of LMDB repos need to close
cleanly, and the previous 10 s window meant effectively every restart was a hard kill, which the 2026-07-29 incident
(issue #142) showed can discard acknowledged writes held in a wedged store. The 10-minute backoff prevents restart
storms: a persistently wedged repo used to trigger a kill every probe interval, multiplying the data-loss windows; now
the probe reports unhealthy without re-killing until the backoff elapses.

**Auto-restart is off by default since 2026-07-31** (`RDF4J_HEALTHCHECK_RESTART=off`). Both probes still run and
still record failures, so a wedge is visible (the container goes unhealthy, timestamps land in `/var/info/`), but
nothing kills Tomcat.

Why: on 2026-07-31 the healthcheck killed Tomcat 10 times, 7 of them between 12:00 and 13:55, and it was not curing
anything. Each cycle cost ~110 s of downtime (13:55:14 kill -> 13:57:04 back up) and the store re-wedged within 11-20
minutes, so the restart only reset a clock. Meanwhile every kill is a roll of the issue #142 dice: acknowledged,
read-back-verified writes reverting. Trading a visible degradation for silent data loss is the wrong way round.

Attribution, so the next reader does not repeat our mistake: 8 of the 10 kills came from the first (direct-query)
probe, only 2 from the federation probe. `/var/info/restart` is the kill log; `/var/info/federation-restart` is written
*before* `restart_tomcat`, which often returns early on the backoff, so the two files are not comparable counts.
Disabling the federation probe alone would have prevented 2.

Re-enable with `RDF4J_HEALTHCHECK_RESTART=on` once the underlying LMDB `ValueStore$ReadTxn` leak is confirmed
resolved (present through 5.3.2 even after #5807; the pooled read transactions of PR#5974, in the default image,
should address it, but verify in production first; see eclipse-rdf4j/rdf4j#5970).
