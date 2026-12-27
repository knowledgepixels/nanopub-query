import json, os, re, sys, collections
from decimal import Decimal, InvalidOperation
B = os.environ.get('BENCH_DIR') or os.path.expanduser('~/.cache/npq304-bench')
E = ['rdf4j', 'virtuoso', 'oxigraph', 'qlever', 'fuseki']
R = {e: json.load(open(B + f'/export/result-{e}.json')) for e in E}
W = json.load(open(B + '/export/workload.json'))
dt = re.compile(r'^(\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d)(\.\d+)?(Z|[+-]\d\d:\d\d)?$'); num = re.compile(r'^[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?$')
def norm(v):
    m = dt.match(v)
    if m:
        f = (m.group(2) or '').rstrip('0').rstrip('.'); tz = m.group(3) or ''
        return m.group(1) + f + ('Z' if tz in ('+00:00', '-00:00') else tz)
    if num.match(v):
        try:
            d = Decimal(v); return format(d.normalize(), 'f') if d != 0 else '0'
        except InvalidOperation: pass
    return v
def key(x):
    if x['status'] != 200 or x.get('first_ms', 0) > 29000 or x.get('data') is None: return None
    return json.dumps(sorted([' '.join(sorted(norm(t) for t in re.split(r'[\n ]+', v))) for v in row] for row in x['data']))
out = []
for i in range(len(W)):
    k = {e: key(R[e][i]) for e in E}
    if k['rdf4j'] is None or k['virtuoso'] is None or k['rdf4j'] == k['virtuoso']: continue
    others = [e for e in E[2:] if k[e] is not None]
    with_r = [e for e in others if k[e] == k['rdf4j']]; with_v = [e for e in others if k[e] == k['virtuoso']]
    limit = bool(re.search(r'limit\s+\d+\s*$', W[i]['sparql'].strip(), re.I)); order = bool(re.search(r'order\s+by', W[i]['sparql'], re.I))
    out.append(dict(i=i, name=W[i]['name'], weight=W[i]['weight'], others=others, with_r=with_r, with_v=with_v, rows={e: R[e][i].get('rows') for e in E}, limit=limit, order=order))
json.dump(out, open(B + '/export/vote.json', 'w'))
tot = sum(o['weight'] for o in out)
def cat(o):
    if o['with_r'] and not o['with_v']: return 'others side with RDF4J (%d)' % len(o['with_r']) if len(o['with_r']) >= 2 else 'one other engine sides with RDF4J'
    if o['with_v'] and not o['with_r']: return 'others side with Virtuoso'
    if o['with_v'] and o['with_r']: return 'others split'
    return 'no other engine answered' if not o['others'] else 'every engine differs'
c = collections.Counter(); cw = collections.Counter(); names = collections.defaultdict(collections.Counter)
for o in out: k = re.sub(r' \(\d\)', '', cat(o)); c[k] += 1; cw[k] += o['weight']; names[k][o['name']] += 1
print(f"requests where Virtuoso and RDF4J differ beyond formatting: {len(out)}")
for k, n in c.most_common(): print(f"  {n:3} requests ({100*cw[k]/tot:4.1f}% of these by traffic)  {k}: " + ", ".join(f"{a}({b})" for a, b in names[k].most_common(7)))
