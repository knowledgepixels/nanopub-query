"""Classifies the sampled requests by the repositories their query needs.

Prints the share of requests an instance could serve with a given set of repositories,
and writes the requests whose query touches only the `full` repository.

Input:  $BENCH_DIR/export/requests.json       (from sample.py)
        $BENCH_DIR/export/grlc-queries.csv    (columns q, e, sparql: all published queries)
Output: $BENCH_DIR/export/requests-full-only.json
"""
import json, re, collections, os, csv
csv.field_size_limit(10**9)
B = os.environ.get('BENCH_DIR') or os.path.expanduser('~/.cache/npq304-bench')
reqs = json.load(open(B + '/export/requests.json'))
rows = {}
for r in csv.DictReader(open(B + '/export/grlc-queries.csv', newline='')):
    m = re.match(r'https://w3id\.org/np/(RA[A-Za-z0-9_-]{43})[#/](.*)$', r['q'])
    if m: rows[m.group(1) + '/' + m.group(2)] = r
def kinds(r):
    """Repository of the endpoint, repositories of the SERVICE calls, and whether a SERVICE target is a variable."""
    k = lambda u: (re.search(r'repo/([^/>\s]+)', u.replace('\\u002F', '/')) or [None, 'OTHER'])[1]
    sv = set()
    for t in re.findall(r'service\s+(?:silent\s+)?<([^>]+)>', r['sparql'], re.I):
        sv.add(k(t) if 'nanopub-query' in t else 'EXTERNAL')
    return k(r['e']), sv, bool(re.search(r'service\s+(?:silent\s+)?\?', r['sparql'], re.I))
total = len(reqs); unknown = collections.Counter()
ep_traffic = collections.Counter(); info = {}
for path, status, dur, params in reqs:
    r = rows.get(path)
    if not r: unknown[path] += 1; continue
    if path not in info: info[path] = kinds(r)
    ep_traffic[info[path][0]] += 1
print("requests:", total, "| with a query that is not in the list of published queries:", sum(unknown.values()), "over", len(unknown), "paths")
print("traffic by endpoint repo:", {k: f"{100*v/total:.1f}%" for k, v in ep_traffic.most_common()})
sets = [("full", {"full"}), ("full+trust", {"full", "trust"}), ("full+meta+trust+last30d+empty", {"full", "meta", "trust", "last30d", "empty"}),
        ("... +spaces", {"full", "meta", "trust", "last30d", "empty", "spaces"}), ("... +spaces+text", {"full", "meta", "trust", "last30d", "empty", "spaces", "text"})]
for name, s in sets:
    ok = lambda p: p in info and info[p][0] in s and (info[p][1] - {'EXTERNAL'}) <= s and not info[p][2]
    n = sum(1 for p, *_ in reqs if ok(p)); q = sum(1 for p in info if ok(p))
    print(f"{name:34} requests servable: {100*n/total:5.1f}%   ({q} of {len(info)} distinct queries seen)")
fo = [(p, st, d, pr) for p, st, d, pr in reqs if p in info and info[p][0] == 'full' and (info[p][1] - {'EXTERNAL'}) <= {'full'} and not info[p][2]]
byq = collections.Counter(p for p, *_ in fo)
print("\nfull-only requests:", len(fo), "distinct queries:", len(byq), "distinct (query, params):", len(set((p, pr) for p, _, _, pr in fo)))
durs = sorted(d for _, st, d, _ in fo if st == 200)
pc = lambda a, q: a[min(len(a)-1, int(q*len(a)))]
print("production duration of full-only requests (ms): p50 %d p90 %d p99 %d max %d" % (pc(durs, .5), pc(durs, .9), pc(durs, .99), durs[-1]))
print("top full-only queries by requests:")
for p, n in byq.most_common(12):
    d = sorted(x[2] for x in fo if x[0] == p and x[1] == 200) or [0]
    print(f"  {n:6}  p50 {pc(d,.5):5} ms  p99 {pc(d,.99):6} ms  {p.split('/')[1]}")
json.dump(fo, open(B + '/export/requests-full-only.json', 'w'))
