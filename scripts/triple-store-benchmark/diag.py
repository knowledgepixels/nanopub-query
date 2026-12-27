import json, os, sys, time, urllib.request, urllib.error, urllib.parse
ENG = {'rdf4j': 'http://localhost:18181/rdf4j-server/repositories/full?timeout=30', 'oxigraph': 'http://localhost:17878/query', 'qlever': 'http://localhost:17001/', 'virtuoso': 'http://localhost:18890/sparql'}
PFX = """prefix np: <http://www.nanopub.org/nschema#> prefix npa: <http://purl.org/nanopub/admin/> prefix npx: <http://purl.org/nanopub/x/>
prefix dct: <http://purl.org/dc/terms/> prefix rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#> prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> prefix xsd: <http://www.w3.org/2001/XMLSchema#>
"""
def call(eng, q, accept='text/csv'):
    if eng == 'qlever':
        try: urllib.request.urlopen('http://localhost:17001/?cmd=clear-cache-complete&access-token=tok', timeout=10).read()
        except Exception: pass
    req = urllib.request.Request(ENG[eng], data=(PFX + q).encode(), headers={'Content-Type': 'application/sparql-query', 'Accept': accept})
    t = time.perf_counter()
    try:
        with urllib.request.urlopen(req, timeout=40) as r: body = r.read(); st = r.status
    except urllib.error.HTTPError as e: body = e.read(); st = e.code
    except Exception as e: body = str(e).encode(); st = 0
    return st, (time.perf_counter() - t) * 1000, body
def run(tests, engines=tuple(os.environ.get('ENGINES', 'rdf4j,oxigraph,qlever').split(','))):
    print(f"{'test':58} " + " ".join(f"{e:>20}" for e in engines))
    for name, q in tests:
        cells = []
        for e in engines:
            st, ms, body = call(e, q)
            if st == 200 and ms < 29500: cells.append(f"{ms:9.0f} ms {max(0, len(body.splitlines())-1):6}r")
            elif st == 200: cells.append(f"{'cut off at 30 s':>20}")
            else: cells.append(f"{('ERR %s ' % st) + body.decode('utf-8','replace').replace(chr(10),' ')[:70]:>20}" if st else f"{'timeout':>20}")
        print(f"{name:58} " + " ".join(cells), flush=True)
if __name__ == '__main__':
    exec(open(sys.argv[1]).read())
