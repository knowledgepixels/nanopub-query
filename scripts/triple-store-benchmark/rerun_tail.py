import json, re, os, sys, time, csv, io, hashlib, urllib.request, urllib.error, socket, collections
csv.field_size_limit(10**9)
B = os.environ.get('BENCH_DIR') or os.path.expanduser('~/.cache/npq304-bench')
url, selfurl = 'http://localhost:17878/query', 'http://localhost:7878/query'
work = json.load(open(B + '/export/workload.json')); res = json.load(open(B + '/export/result-oxigraph.json'))
START = int(sys.argv[1])
def call(q):
    req = urllib.request.Request(url, data=q.encode(), headers={'Content-Type': 'application/sparql-query', 'Accept': 'text/csv'})
    t = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=35) as r: body = r.read(); st = r.status
    except urllib.error.HTTPError as e: body = e.read(); st = e.code
    except Exception as e: body = str(e).encode(); st = 0
    return st, (time.perf_counter() - t) * 1000, body
to_count = collections.Counter(); slow = collections.defaultdict(list)
for i in range(START, len(work)):
    w = work[i]; q = re.sub(r'https://w3id\.org/np/l/nanopub-query-1\.1(/|\\u002F)repo/full', selfurl, w['sparql'])
    rec = {'path': w['path'], 'params': w['params'], 'weight': w['weight'], 'rerun': True}
    if to_count[w['path']] >= 2: rec.update(status=-1, note='skipped after 2 timeouts of this query'); res[i] = rec; continue
    if len(slow[w['path']]) >= 4 and min(slow[w['path']]) > 5000: rec.update(status=-2, note='not run: slow query'); res[i] = rec; continue
    st, ms1, body = call(q); rec['status'] = st; rec['first_ms'] = ms1; slow[w['path']].append(ms1)
    if st == 200:
        rows = list(csv.reader(io.StringIO(body.decode('utf-8', errors='replace'))))
        rec['rows'] = max(0, len(rows) - 1); rec['header'] = rows[0] if rows else []
        rec['data'] = sorted(rows[1:]) if len(rows) <= 2001 else None
        rec['hash'] = hashlib.sha1(json.dumps(sorted(rows[1:])).encode()).hexdigest()
        rec['warm_ms'] = min(call(q)[1] for _ in range(2)) if ms1 < 2000 else ms1
        if ms1 > 29000: to_count[w['path']] += 1
    else:
        rec['error'] = body.decode('utf-8', errors='replace')[:300]; to_count[w['path']] += 1; rec['timeout'] = True
    res[i] = rec
    print(i, w['name'], st, round(ms1), rec.get('rows'), flush=True)
res[335]['note'] = 'server killed (out of memory) while running this request'; res[335]['oom'] = True
json.dump(res, open(B + '/export/result-oxigraph.json', 'w'))
