"""Production initialization and real gateway/ledger checks over loopback HTTP."""

import sys
import uuid
from decimal import Decimal
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'tests' / 'integration'))
from client import Client, completion, eventually


def client(base, token=None):
    result = Client(session=True)
    result.base = base
    if token:
        result.headers['X-Admin-Token'] = token
    return result


def assert_demo_disabled(base, admin):
    demo = client(base)
    demo.headers['Authorization'] = 'Bearer ag-demo-key'
    if demo.call('GET', '/v1/models')[0] != 401:
        raise AssertionError('Public demo key remains active in production initialization')
    channels = admin.json('GET', '/api/admin/channels')
    models = admin.json('GET', '/api/admin/models')
    if any(row['enabled'] for row in channels + models):
        raise AssertionError('Demo channels/models must start disabled in production')


def configure_catalog(admin, suffix):
    secret = 'deployment-probe-' + uuid.uuid4().hex
    channel = admin.json('POST', '/api/admin/channels', {
        'name': 'deployment-' + suffix, 'baseUrl': 'http://mock-primary:8090',
        'apiKey': secret, 'weight': 1, 'enabled': True,
    })
    if not channel.get('hasApiKey') or secret in str(channel):
        raise AssertionError('Channel secret storage/response masking failed')
    if not admin.json('POST', '/api/admin/channels/' + str(channel['id']) + '/probe', {})['ok']:
        raise AssertionError('Production channel probe failed')
    alias = 'deployment-' + suffix
    admin.json('POST', '/api/admin/models', {
        'alias': alias, 'displayName': 'Fresh install acceptance',
        'inputPrice': '3', 'outputPrice': '7', 'enabled': True,
        'routes': [{'channelId': channel['id'], 'upstreamModel': 'deployment-provider-model'}],
    })
    return alias


def configured_user(base, admin, suffix):
    issued = admin.json('POST', '/api/admin/tenants', {
        'name': 'Fresh install ' + suffix, 'tokenBalance': 100000, 'qpsLimit': 100,
    })
    user = client(base)
    user.headers['Authorization'] = 'Bearer ' + issued['apiKey']
    return user


def assert_generation(base, admin):
    suffix = uuid.uuid4().hex[:10]
    alias = configure_catalog(admin, suffix)
    user = configured_user(base, admin, suffix)
    eventually(lambda: user.call('GET', '/v1/models'), lambda value: value[0] == 200 and any(
        item['id'] == alias for item in value[1].get('data', [])))
    status, body, headers = user.call('POST', '/v1/chat/completions', completion(alias))
    if status != 200 or body.get('model') != alias or body.get('usage', {}).get('total_tokens') != 13:
        raise AssertionError('Fresh-install nonstream alias completion failed')
    rows = eventually(lambda: admin.json('GET', '/api/admin/requests?model=' + alias)['items'],
                      lambda values: any(row['requestId'] == headers['X-Request-ID'] for row in values))
    row = next(row for row in rows if row['requestId'] == headers['X-Request-ID'])
    if row['status'] != 'SUCCESS' or Decimal(str(row['costAmount'])) != Decimal('0.000071'):
        raise AssertionError('Fresh-install asynchronous billing amount is incorrect')
    stats = admin.json('GET', '/api/admin/overview?days=7')
    if Decimal(str(stats['summary']['totalCost'])) != Decimal('0.000071'):
        raise AssertionError('Fresh-install cost overview disagrees with the new ledger')
    return {'status': status, 'tokens': 13, 'costUsd': '0.000071', 'aliasMapped': True}
