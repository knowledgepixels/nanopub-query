"""Turns a Loki export of "Query stats" log lines into the list of requests.

Input:  $BENCH_DIR/export/query-stats-sample.jsonl  (one Loki query_range response per line)
Output: $BENCH_DIR/export/requests.json             (list of [path, status, durationMs, params])
"""
import json, re, collections, os
B = os.environ.get('BENCH_DIR') or os.path.expanduser('~/.cache/npq304-bench')
reqs = []; per_window = []
for line in open(B + '/export/query-stats-sample.jsonl'):
    line = line.strip()
    if not line: continue
    try: d = json.loads(line)
    except Exception: per_window.append(-1); continue
    n = 0
    for st in d.get('data', {}).get('result', []):
        for ts, raw in st['values']:
            try: msg = json.loads(raw)['message']
            except Exception: continue
            m = re.match(r'Query stats: path=(\S+) status=(\d+) durationMs=(-?\d+) params=(.*)$', msg)
            if m: reqs.append((m.group(1), int(m.group(2)), int(m.group(3)), m.group(4))); n += 1
    per_window.append(n)
print("windows:", len(per_window), "lines per window: min/median/max", min(per_window), sorted(per_window)[len(per_window)//2], max(per_window), "| total requests:", len(reqs))
json.dump(reqs, open(B + '/export/requests.json', 'w'))
print("distinct query paths:", len(collections.Counter(r[0] for r in reqs)))
print("status:", dict(collections.Counter(r[1] for r in reqs).most_common(8)))
