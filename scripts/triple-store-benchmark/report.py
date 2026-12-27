import json, os, re, sys, collections
from decimal import Decimal, InvalidOperation
B = os.environ.get('BENCH_DIR') or os.path.expanduser('~/.cache/npq304-bench')
engines = [e for e in ['rdf4j', 'oxigraph', 'qlever', 'fuseki', 'virtuoso'] if os.path.exists(B + f'/export/result-{e}.json')]
R = {e: json.load(open(B + f'/export/result-{e}.json')) for e in engines}
for e in R:
    for x in R[e]:
        if x['status'] == 200 and x['first_ms'] > 29000: x['status'] = 299; x['cut'] = True
        if x.get('oom'): x['status'] = 598
work = json.load(open(B + '/export/workload.json'))
N = len(work); W = sum(w['weight'] for w in work)
dt = re.compile(r'^(\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d)(\.\d+)?(Z|[+-]\d\d:\d\d)?$')
num = re.compile(r'^[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?$')
def norm(v):
    m = dt.match(v)
    if m:
        f = (m.group(2) or '').rstrip('0').rstrip('.'); tz = m.group(3) or ''
        return m.group(1) + f + ('Z' if tz in ('+00:00', '-00:00') else tz)
    if num.match(v):
        try:
            d = Decimal(v); return format(d.normalize(), 'f') if d != 0 else '0'
        except InvalidOperation: pass
    if v in ('true', 'false'): return v
    return v
def norm2(v):
    return ' '.join(sorted(norm(t) for t in re.split(r'[\n ]+', v)))
def wpct(pairs, q):
    pairs = sorted(pairs); tot = sum(w for _, w in pairs); acc = 0
    for v, w in pairs:
        acc += w
        if acc >= q * tot: return v
    return pairs[-1][0] if pairs else float('nan')
print(f"workload: {N} requests over {len(set(w['path'] for w in work))} queries, standing for {W:.0f} production requests\n")
print(f"{'engine':9} {'ok':>4} {'cut':>4} {'t/out':>5} {'skip':>4} {'err':>4} | weighted share answered | first run ms p50/p90/p99 | repeat ms p50/p90/p99 | sum of first runs")
for e in engines:
    r = R[e]; ok = [x for x in r if x['status'] == 200]
    cut = sum(1 for x in r if x.get('cut')); to = sum(1 for x in r if x.get('timeout') and not x.get('cut')); sk = sum(1 for x in r if x['status'] < 0); er = len(r) - len(ok) - to - sk - cut
    share = sum(x['weight'] for x in ok) / W
    f = [(x['first_ms'], x['weight']) for x in ok]; w2 = [(x['warm_ms'], x['weight']) for x in ok]
    print(f"{e:9} {len(ok):4} {cut:4} {to:5} {sk:4} {er:4} | {100*share:22.1f}% | {wpct(f,.5):7.0f} {wpct(f,.9):6.0f} {wpct(f,.99):7.0f} | {wpct(w2,.5):6.0f} {wpct(w2,.9):6.0f} {wpct(w2,.99):7.0f} | {sum(x['first_ms'] for x in ok)/1000:8.0f} s")
print("\nerrors by engine:")
for e in engines:
    c = collections.Counter(); ex = {}
    for x in R[e]:
        if x['status'] not in (200,):
            k = 'skipped after timeouts' if x['status'] < 0 else 'cut off at time limit, sent as 200' if x.get('cut') else 'server killed (out of memory)' if x['status'] == 598 else ('timeout' if x.get('timeout') else re.sub(r'\d+', 'N', re.sub(r'"[^"]*"|<[^>]*>|\?\w+', '_', x.get('error', '').strip().replace('\n', ' ')))[:100])
            c[(k, x['path'].split('/')[1])] += 1
    for (k, name), n in c.most_common(12): print(f"  {e:9} {n:3} x {name:45} {k}")
if 'rdf4j' in R:
    base = R['rdf4j']
    print("\nresults compared with RDF4J (requests both answered):")
    for e in engines:
        if e == 'rdf4j': continue
        cat = collections.Counter(); wcat = collections.Counter(); ex = collections.defaultdict(list)
        for a, b in zip(base, R[e]):
            if a['status'] != 200 or b['status'] != 200: continue
            if a['hash'] == b['hash']: k = 'identical'
            elif a.get('data') is not None and b.get('data') is not None and sorted([norm(v) for v in row] for row in a['data']) == sorted([norm(v) for v in row] for row in b['data']): k = 'same after number/date normalisation'
            elif a.get('data') is not None and b.get('data') is not None and sorted([norm2(v) for v in row] for row in a['data']) == sorted([norm2(v) for v in row] for row in b['data']): k = 'same apart from order inside concatenated cells'
            elif a['rows'] == b['rows']: k = 'same row count, different values'
            else: k = 'different row count'
            cat[k] += 1; wcat[k] += a['weight']
            if k not in ('identical',): ex[k].append((a['path'].split('/')[1], a['rows'], b['rows']))
        tot = sum(cat.values()); wt = sum(wcat.values())
        for k, n in cat.most_common():
            names = collections.Counter(x[0] for x in ex[k])
            print(f"  {e:9} {n:4} ({100*n/tot:4.1f}% of requests, {100*wcat[k]/wt:4.1f}% by traffic)  {k}" + ("" if k == 'identical' else "   e.g. " + ", ".join(f"{a}({b})" for a, b in names.most_common(4))))
    print("\nper query: median repeat time vs RDF4J (queries answered by both), slowest ratios:")
    def med(a): a = sorted(a); return a[len(a)//2]
    bq = collections.defaultdict(list)
    for x in base:
        if x['status'] == 200: bq[x['path']].append(x['warm_ms'])
    for e in engines:
        if e == 'rdf4j': continue
        eq = collections.defaultdict(list)
        for x in R[e]:
            if x['status'] == 200: eq[x['path']].append(x['first_ms'] if e == 'qlever' else x['warm_ms'])
        ratios = sorted(((med(eq[p]) / max(med(bq[p]), 0.5), p.split('/')[1], med(bq[p]), med(eq[p])) for p in eq if p in bq), reverse=True)
        faster = sum(1 for r in ratios if r[0] < 0.8); slower = sum(1 for r in ratios if r[0] > 1.25); slow10 = sum(1 for r in ratios if r[0] > 10)
        print(f"  {e}: {len(ratios)} queries; faster (<0.8x) {faster}, similar {len(ratios)-faster-slower}, slower (>1.25x) {slower}, of which >10x slower {slow10}")
        for ratio, name, bm, em in ratios[:6]: print(f"      {ratio:7.1f}x  {name:45} rdf4j {bm:8.1f} ms  {e} {em:9.1f} ms")
        for ratio, name, bm, em in ratios[-3:]: print(f"      {ratio:7.2f}x  {name:45} rdf4j {bm:8.1f} ms  {e} {em:9.1f} ms")
