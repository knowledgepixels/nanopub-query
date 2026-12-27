import json, re, os, sys, time, csv, io, hashlib, urllib.request, urllib.error, socket, collections
csv.field_size_limit(10**9)
B = os.environ.get('BENCH_DIR') or os.path.expanduser('~/.cache/npq304-bench')
ENG = {
 'rdf4j':    ('http://localhost:18181/rdf4j-server/repositories/full?timeout=30', 'http://localhost:8080/rdf4j-server/repositories/full', {}),
 'oxigraph': ('http://localhost:17878/query', 'http://localhost:7878/query', {}),
 'qlever':   ('http://localhost:17001/', 'http://localhost:7001/', {}),
 'fuseki':   ('http://localhost:13030/full/query?timeout=30', 'http://localhost:3030/full/query', {}),
 'virtuoso': ('http://localhost:18890/sparql', 'http://localhost:8890/sparql', {}),
}
eng = sys.argv[1]; url, selfurl, hdr = ENG[eng]
work = json.load(open(B + '/export/workload.json'))
def call(q):
    req = urllib.request.Request(url, data=q.encode(), headers={'Content-Type': 'application/sparql-query', 'Accept': 'text/csv', **hdr})
    t = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=35) as r: body = r.read(); st = r.status
    except urllib.error.HTTPError as e: body = e.read(); st = e.code
    except (socket.timeout, TimeoutError, urllib.error.URLError, ConnectionError) as e: body = str(e).encode(); st = 0
    return st, (time.perf_counter() - t) * 1000, body
out = []; to_count = collections.Counter(); slow = collections.defaultdict(list); t0 = time.time()
prog = open(B + f'/export/progress-{eng}.jsonl', 'w')
for i, w in enumerate(work):
    q = re.sub(r'https://w3id\.org/np/l/nanopub-query-1\.1(/|\\u002F)repo/full', selfurl, w['sparql'])
    rec = {'path': w['path'], 'params': w['params'], 'weight': w['weight']}
    if to_count[w['path']] >= 2:
        rec.update(status=-1, note='skipped after 2 timeouts of this query'); out.append(rec); continue
    if len(slow[w['path']]) >= 4 and min(slow[w['path']]) > 5000:
        rec.update(status=-2, note='not run: first 4 requests of this query all took over 5 s'); out.append(rec); continue
    st, ms1, body = call(q)
    rec['status'] = st; rec['first_ms'] = ms1; slow[w['path']].append(ms1)
    if st == 200:
        text = body.decode('utf-8', errors='replace')
        rows = list(csv.reader(io.StringIO(text)))
        rec['rows'] = max(0, len(rows) - 1); rec['header'] = rows[0] if rows else []
        rec['data'] = sorted(rows[1:]) if len(rows) <= 2001 else None
        rec['hash'] = hashlib.sha1(json.dumps(sorted(rows[1:])).encode()).hexdigest()
        rec['warm_ms'] = min(call(q)[1] for _ in range(2)) if ms1 < 2000 else ms1
    else:
        rec['error'] = body.decode('utf-8', errors='replace')[:300]
        if st == 0 or ms1 > 29000 or 'imeout' in rec['error'] or 'ime limit' in rec['error'] or 'cancel' in rec['error'].lower(): to_count[w['path']] += 1; rec['timeout'] = True
    out.append(rec)
    prog.write(json.dumps({k: rec.get(k) for k in ('path', 'status', 'first_ms', 'rows', 'timeout')}) + '\n'); prog.flush()
    if (i + 1) % 50 == 0: print(f"{eng}: {i+1}/{len(work)} after {time.time()-t0:.0f}s", flush=True)
json.dump(out, open(B + f'/export/result-{eng}.json', 'w'))
ok = [r for r in out if r['status'] == 200]
print(f"{eng}: done in {time.time()-t0:.0f}s; ok {len(ok)}/{len(out)}; timeouts {sum(1 for r in out if r.get('timeout'))}; skipped {sum(1 for r in out if r['status']<0)}; other errors {sum(1 for r in out if r['status'] not in (200,-1,-2) and not r.get('timeout'))}")
