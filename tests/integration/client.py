"""Small HTTP client for integration checks against the running Compose stack."""

import http.cookiejar
import json
import os
import time
import urllib.error
import urllib.request
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]


def admin_token():
    if os.getenv('ADMIN_TOKEN'):
        return os.environ['ADMIN_TOKEN']
    for line in (ROOT / '.env').read_text(encoding='utf-8').splitlines():
        if line.startswith('ADMIN_TOKEN='):
            return line.split('=', 1)[1]
    raise RuntimeError('ADMIN_TOKEN is missing; run scripts/configure.py first')


class Client:
    def __init__(self, session=False):
        self.base = os.getenv('BASE_URL', 'http://localhost:3000').rstrip('/')
        self.opener = urllib.request.build_opener(
            urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
        self.headers = {} if session else {'X-Admin-Token': admin_token()}

    def call(self, method, path, body=None, headers=None):
        request_headers = {**self.headers, **(headers or {})}
        data = None if body is None else json.dumps(body).encode()
        if data is not None:
            request_headers['Content-Type'] = 'application/json'
        request = urllib.request.Request(self.base + path, data=data,
                                         headers=request_headers, method=method)
        try:
            response = self.opener.open(request, timeout=30)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            raw = response.read().decode('utf-8')
            content_type = response.headers.get('Content-Type', '')
            parsed = json.loads(raw) if 'application/json' in content_type and raw else raw
            return response.status, parsed, response.headers

    def json(self, method, path, body=None, expected=200):
        status, payload, _ = self.call(method, path, body)
        if status != expected:
            raise AssertionError(f'{method} {path} returned {status}, expected {expected}')
        return payload


def eventually(action, condition, timeout=15):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        value = action()
        if condition(value):
            return value
        time.sleep(0.3)
    raise AssertionError('Timed out waiting for a committed asynchronous result')


def completion(alias, stream=False):
    return {'model': alias, 'messages': [{'role': 'user', 'content': 'hello'}],
            'max_tokens': 8, 'stream': stream, 'stream_options': {'include_usage': True}}
