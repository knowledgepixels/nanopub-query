#!/usr/bin/env bash
#
# Exports from one query instance what the authority resolver reads, and the
# space state it has built from it, as input for ResolverReplayExperimentTest
# (see "Replay on live records" in doc/design-space-repositories.md).
#
#   ./export-spaces-replay-input.sh <output-dir>
#   INSTANCE=https://query.example.org ./export-spaces-replay-input.sh <output-dir>
#
# Files written to <output-dir>:
#
#   spaces-extraction.nt     npa:spacesGraph of the spaces repo
#   spaces-admin.nt          npa:graph of the spaces repo (load numbers, keys, invalidations)
#   trust-state.nt           the current trust-state graph of the trust repo
#   trust-state-graph.txt    the IRI of that graph
#   meta-introductions.nt    the introductions in the meta repo (source of the pending accounts)
#   live-state.nt            the space-state graph the instance pointed to
#   instance-before.txt      the instance's response headers before the export
#   instance-after.txt       and after it
#
# One instance is addressed directly, not through a load balancer, so that all
# files come from the same state. Exit code is 1 when the load counter moved
# during the export; run it again then.

set -euo pipefail

if [ $# -ne 1 ]; then
  echo "usage: $0 <output-dir>" >&2
  exit 2
fi
OUT=$1
INSTANCE=${INSTANCE:-"https://query.knowledgepixels.com"}
UA=nanopub-query-replay-export
NPA=http://purl.org/nanopub/admin/

mkdir -p "$OUT"
cd "$OUT"

headers() { curl -s -I -m 20 -A "$UA" "$INSTANCE/" | grep -i 'nanopub-query' | tr -d '\r'; }

# construct <repo> <query> <file>
construct() {
  curl -s -m 300 -G "$INSTANCE/repo/$1" -H 'Accept: application/n-triples' -A "$UA" \
    --data-urlencode "query=$2" -o "$3" -w "$3 http=%{http_code} time=%{time_total}s\n"
}

headers > instance-before.txt

construct spaces "CONSTRUCT { ?s ?p ?o } WHERE { GRAPH <${NPA}spacesGraph> { ?s ?p ?o } }" spaces-extraction.nt
construct spaces "CONSTRUCT { ?s ?p ?o } WHERE { GRAPH <${NPA}graph> { ?s ?p ?o } }" spaces-admin.nt
construct trust "CONSTRUCT { ?s ?p ?o } WHERE {
  GRAPH <${NPA}graph> { <${NPA}thisRepo> <${NPA}hasCurrentTrustState> ?g }
  GRAPH ?g { ?s ?p ?o } }" trust-state.nt
curl -s -m 60 -G "$INSTANCE/repo/trust" -H 'Accept: text/csv' -A "$UA" \
  --data-urlencode "query=SELECT ?g WHERE { GRAPH <${NPA}graph> { <${NPA}thisRepo> <${NPA}hasCurrentTrustState> ?g } }" \
  | tail -1 | tr -d '\r' > trust-state-graph.txt
construct meta "PREFIX npa: <${NPA}> PREFIX npx: <http://purl.org/nanopub/x/>
CONSTRUCT {
  ?np npa:isIntroductionOf ?agent ; npa:declaresPubkey ?pubkey ;
      npa:hasValidSignatureForPublicKeyHash ?pkh ; npa:hasLoadNumber ?ln .
  ?inv npx:invalidates ?np ; npa:hasValidSignatureForPublicKeyHash ?ipkh .
} WHERE { GRAPH npa:graph {
  ?np npa:isIntroductionOf ?agent ; npa:declaresPubkey ?pubkey ;
      npa:hasValidSignatureForPublicKeyHash ?pkh ; npa:hasLoadNumber ?ln .
  OPTIONAL { ?inv npx:invalidates ?np ; npa:hasValidSignatureForPublicKeyHash ?ipkh }
} }" meta-introductions.nt
construct spaces "CONSTRUCT { ?s ?p ?o } WHERE {
  GRAPH <${NPA}graph> { <${NPA}thisRepo> <${NPA}hasCurrentSpaceState> ?g }
  GRAPH ?g { ?s ?p ?o } }" live-state.nt

headers > instance-after.txt

wc -l ./*.nt
if ! diff -q <(grep -i 'load-counter' instance-before.txt) <(grep -i 'load-counter' instance-after.txt) > /dev/null; then
  echo "The load counter moved during the export: the files are not from one state. Run again." >&2
  exit 1
fi
