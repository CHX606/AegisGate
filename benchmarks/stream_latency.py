"""Measure first SSE content and full completion; Python standard library only."""

import argparse
import concurrent.futures
import json
import os
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path


def arguments():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--url', default='http://localhost:8080')
    parser.add_argument('--requests', type=int, default=20)
    parser.add_argument('--concurrency', type=int, default=2)
    parser.add_argument('--timeout', type=float, default=30)
    parser.add_argument('--output', default='benchmarks/results/stream.json')
    args = parser.parse_args()
    if not 1 <= args.concurrency <= 100 or not 1 <= args.requests <= 100000:
        parser.error('requests must be 1..100000 and concurrency must be 1..100')
    if not 0 < args.timeout <= 300:
        parser.error('timeout must be greater than 0 and at most 300 seconds')
    return args


def request_body():
    return json.dumps({
        'model': 'demo-model', 'max_tokens': 16, 'stream': True,
        'stream_options': {'include_usage': True},
        'messages': [{'role': 'user', 'content': 'Say hello.'}],
    }).encode()


def has_content(payload):
    choices = payload.get('choices', [])
    return any(choice.get('delta', {}).get('content') for choice in choices)


def read_events(response, started, deadline):
    first = None
    done = False
    for raw in response:
        if time.perf_counter() > deadline:
            raise TimeoutError('stream exceeded the total request deadline')
        if not raw.startswith(b'data:'):
            continue
        value = raw[5:].strip()
        if value == b'[DONE]':
            done = True
            break
        if value and has_content(json.loads(value)) and first is None:
            first = (time.perf_counter() - started) * 1000
    return first, done


def one_request(args, index):
    started = time.perf_counter()
    request = urllib.request.Request(
        f'{args.url.rstrip("/")}/v1/chat/completions', data=request_body(),
        headers={'Authorization': f'Bearer {os.getenv("API_KEY", "ag-demo-key")}',
                 'Content-Type': 'application/json'},
    )
    result = {'request': index, 'ok': False, 'status': None}
    try:
        with urllib.request.urlopen(request, timeout=args.timeout) as response:
            first, done = read_events(response, started, started + args.timeout)
            result.update(status=response.status, ttftMs=first, ok=done,
                          upstream=response.headers.get('X-Upstream-Node'),
                          fallback=response.headers.get('X-Fallback-Triggered') == 'true',
                          requestId=response.headers.get('X-Request-ID'))
    except urllib.error.HTTPError as error:
        result.update(status=error.code, error=error.read(2048).decode(errors='replace'))
    except (OSError, ValueError, TimeoutError) as error:
        result['error'] = f'{type(error).__name__}: {error}'
    result['durationMs'] = (time.perf_counter() - started) * 1000
    return result


def percentiles(values):
    if not values:
        return None
    values = sorted(values)
    return {f'p{p}': values[min(len(values) - 1, round((len(values) - 1) * p / 100))]
            for p in (50, 95, 99)}


def main():
    args = arguments()
    started = time.perf_counter()
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.concurrency) as pool:
        rows = list(pool.map(lambda index: one_request(args, index), range(args.requests)))
    elapsed = time.perf_counter() - started
    report = {
        'measuredAt': datetime.now(timezone.utc).isoformat(),
        'settings': vars(args), 'elapsedSeconds': elapsed,
        'requestsPerSecond': len(rows) / elapsed,
        'successRate': sum(row['ok'] for row in rows) / len(rows),
        'ttftMs': percentiles([r['ttftMs'] for r in rows if r.get('ttftMs') is not None]),
        'durationMs': percentiles([r['durationMs'] for r in rows]), 'requests': rows,
    }
    target = Path(args.output)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding='utf-8')
    print(json.dumps({k: v for k, v in report.items() if k != 'requests'}, indent=2))
    if any(not row['ok'] for row in rows):
        raise SystemExit(1)


if __name__ == '__main__':
    main()
