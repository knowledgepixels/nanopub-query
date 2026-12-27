import json, re, collections, os, csv, random, urllib.parse
csv.field_size_limit(10**9)
B = os.environ.get('BENCH_DIR') or os.path.expanduser('~/.cache/npq304-bench')
fo = json.load(open(B + '/export/requests-full-only.json'))
rows = {}
for r in csv.DictReader(open(B + '/export/grlc-queries.csv', newline='')):
    m = re.match(r'https://w3id\.org/np/(RA[A-Za-z0-9_-]{43})[#/](.*)$', r['q'])
    if m: rows[m.group(1) + '/' + m.group(2)] = r
DEFAULTS = {'rdf':'http://www.w3.org/1999/02/22-rdf-syntax-ns#','rdfs':'http://www.w3.org/2000/01/rdf-schema#','xsd':'http://www.w3.org/2001/XMLSchema#','owl':'http://www.w3.org/2002/07/owl#','fn':'http://www.w3.org/2005/xpath-functions#'}
def esc(s): return s.replace('\\', '\\\\').replace('\n', '\\n').replace('"', '\\"')
def pname(ph): return re.sub(r'_multi$', '', re.sub(r'_iri$', '', re.sub(r'_multi_val$', '', re.sub(r'^_+', '', ph))))
def expand(sparql, params):
    phs = []
    for ph in re.findall(r'[?$](_[A-Za-z0-9_]+)', sparql):
        if ph not in phs: phs.append(ph)
    out = sparql
    for ph in phs:
        vals = params.get(pname(ph))
        multi = ph.endswith('_multi') or ph.endswith('_multi_iri') or ph.endswith('_multi_val')
        iri = ph.endswith('_iri')
        if not vals:
            if not ph.startswith('__'): raise ValueError('missing ' + ph)
            if multi: out = re.sub(r'(?i)values\s*\?' + ph + r'\s*\{\s*\}(\s*\.)?', '', out)
            continue
        ser = lambda v: '<' + v + '>' if iri else '"' + esc(v) + '"'
        if multi:
            out = re.sub(r'((?i:values))\s*\?' + ph + r'\s*\{\s*\}', lambda m: m.group(1) + ' ?' + ph + ' { ' + ' '.join(ser(v) for v in vals) + ' }', out)
        else:
            out = re.sub(r'\?' + ph + r'(?![A-Za-z0-9_])', lambda m: ser(vals[0]), out)
    declared = set(p.lower() for p in re.findall(r'(?i)\bprefix\s+([A-Za-z0-9_-]*):', out))
    return ''.join(f'PREFIX {p}: <{u}>\n' for p, u in DEFAULTS.items() if p not in declared) + out
random.seed(304)
byq = collections.defaultdict(lambda: collections.Counter())
prod = collections.defaultdict(list)
for p, st, d, pr in fo:
    byq[p][pr] += 1
    if st == 200: prod[(p, pr)].append(d)
K = 15
work = []; skipped = collections.Counter(); latest = 0
for p, c in byq.items():
    keys = sorted(c)                      # distinct param strings
    pick = random.sample(keys, K) if len(keys) > K else keys
    for pr in pick:
        params = urllib.parse.parse_qs(pr, keep_blank_values=False)
        if params.get('api-version') == ['latest']: latest += 1
        try: q = expand(rows[p]['sparql'], params)
        except ValueError as e: skipped[str(e)] += 1; continue
        d = sorted(prod.get((p, pr), []))
        work.append({'path': p, 'name': p.split('/')[1], 'params': pr, 'weight': sum(c.values()) / len(pick), 'prod_ms': d[len(d)//2] if d else None, 'sparql': q})
json.dump(work, open(B + '/export/workload.json', 'w'))
print("queries:", len(byq), "| workload requests:", len(work), "| skipped (missing mandatory param):", dict(skipped), "| api-version=latest:", latest)
print("total weight (requests represented):", round(sum(w['weight'] for w in work)), "of", len(fo))
left = sum(1 for w in work if re.search(r'[?$]_[A-Za-z]', w['sparql']))
print("requests with a placeholder left unbound (optional, not given):", left)
