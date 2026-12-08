"""Compare equivalent cursor and offset pages over the authenticated trade API."""

import argparse
import json
import os
import statistics
import time
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from pathlib import Path


def arguments():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--url', default='http://localhost:8081')
    parser.add_argument('--offset', type=int, default=500000)
    parser.add_argument('--limit', type=int, default=20)
    parser.add_argument('--rounds', type=int, default=20)
    parser.add_argument('--output', default='benchmarks/results/pagination.json')
    args = parser.parse_args()
    if args.offset < 1 or not 1 <= args.limit <= 100 or not 1 <= args.rounds <= 1000:
        parser.error('offset >= 1, limit 1..100, rounds 1..1000 required')
    return args


def fetch(args, path, params):
    query = urllib.parse.urlencode(params)
    request = urllib.request.Request(
        f'{args.url.rstrip("/")}{path}?{query}',
        headers={'Authorization': f'Bearer {os.getenv("API_KEY", "ag-demo-key")}'},
    )
    started = time.perf_counter()
    with urllib.request.urlopen(request, timeout=60) as response:
        body = json.load(response)
    return body, (time.perf_counter() - started) * 1000


def page_items(body):
    return body if isinstance(body, list) else body['items']


def sample_pair(args, cursor, reverse):
    routes = [
        ('offset', '/api/billing/offset', {'offset': args.offset, 'limit': args.limit}),
        ('cursor', '/api/billing', {'cursor': cursor, 'limit': args.limit}),
    ]
    readings = {}
    pages = {}
    for name, path, params in reversed(routes) if reverse else routes:
        body, duration = fetch(args, path, params)
        readings[name] = duration
        pages[name] = [str(item['id']) for item in page_items(body)]
    if pages['offset'] != pages['cursor']:
        raise RuntimeError('Pages differ: stop concurrent billing writes before benchmarking')
    return readings


def summarize(values):
    values = sorted(values)
    return {'meanMs': statistics.mean(values), 'medianMs': statistics.median(values),
            'p95Ms': values[round((len(values) - 1) * 0.95)]}


def main():
    args = arguments()
    anchor, _ = fetch(args, '/api/billing/offset', {'offset': args.offset - 1, 'limit': 1})
    rows = page_items(anchor)
    if not rows:
        raise SystemExit('Not enough rows: load scripts/seed_billing.sql first')
    cursor = rows[0]['id']
    sample_pair(args, cursor, False)
    samples = [sample_pair(args, cursor, i % 2 == 1) for i in range(args.rounds)]
    report = {
        'measuredAt': datetime.now(timezone.utc).isoformat(), 'settings': vars(args),
        'cursor': str(cursor), 'samples': samples,
        'offset': summarize([row['offset'] for row in samples]),
        'cursorTiming': summarize([row['cursor'] for row in samples]),
        'measurement': 'HTTP round trip including authentication, SQL and JSON serialization',
    }
    target = Path(args.output)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(report, indent=2), encoding='utf-8')
    print(json.dumps(report, indent=2))


if __name__ == '__main__':
    main()
