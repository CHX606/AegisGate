"""Run after management checks; isolate routes and always restore mock faults."""

import json
import unittest
import uuid
from contextlib import contextmanager
from decimal import Decimal

from client import Client, completion, eventually


@contextmanager
def mock_fault(port, status):
    client = Client()
    client.base = f'http://localhost:{port}'
    previous = client.json('GET', '/admin/stats')['fault']
    try:
        client.json('POST', '/admin/fault', {
            'status': status, 'firstByteDelayMs': 0,
            'chunkDelayMs': 0, 'disconnectAfterChunks': None,
        })
        yield
    finally:
        client.json('POST', '/admin/fault', previous)


class FailureIntegration(unittest.TestCase):
    def setUp(self):
        self.admin = Client()
        self.suffix = uuid.uuid4().hex[:10]
        self.alias = 'fault-' + self.suffix
        self.primary = self.create_channel('primary', 'mock-primary', 100)
        self.backup = self.create_channel('backup', 'mock-backup', 1)
        self.initial = len(json.dumps(completion(self.alias)).encode()) + 8 + 64
        issued = self.admin.json('POST', '/api/admin/tenants', {
            'name': 'Failure integration ' + self.suffix,
            'tokenBalance': self.initial, 'qpsLimit': 100,
        })
        self.tenant = issued['tenant']
        self.addCleanup(self.disable_tenant)
        self.user = Client(session=True)
        self.user.headers['Authorization'] = 'Bearer ' + issued['apiKey']

    def create_channel(self, name, host, weight):
        channel = self.admin.json('POST', '/api/admin/channels', {
            'name': 'fault-' + name + '-' + self.suffix,
            'baseUrl': f'http://{host}:8090', 'weight': weight, 'enabled': True,
        })
        self.addCleanup(self.admin.json, 'DELETE', '/api/admin/channels/' + str(channel['id']))
        return channel

    def create_model(self, alias, channels):
        model = self.admin.json('POST', '/api/admin/models', {
            'alias': alias, 'displayName': 'Failure integration model',
            'inputPrice': '3', 'outputPrice': '7', 'enabled': True,
            'routes': [{'channelId': channel['id'], 'upstreamModel': 'failure-provider-model'}
                       for channel in channels],
        })
        self.addCleanup(self.admin.json, 'DELETE', '/api/admin/models/' + str(model['id']))
        eventually(lambda: self.user.call('GET', '/v1/models'),
                   lambda value: value[0] == 200 and any(
                       row['id'] == alias for row in value[1].get('data', [])))

    def disable_tenant(self):
        self.admin.json('PUT', '/api/admin/tenants/' + str(self.tenant['id']), {
            'name': self.tenant['name'], 'enabled': False, 'qpsLimit': 100,
        })

    def billing_row(self, request_id, alias):
        path = f'/api/admin/requests?model={alias}&limit=100'
        rows = eventually(lambda: self.admin.json('GET', path)['items'],
                          lambda values: any(row['requestId'] == request_id for row in values))
        return next(row for row in rows if row['requestId'] == request_id)

    def test_01_all_routes_fail_without_charge_and_reservation_is_refunded(self):
        self.create_model(self.alias, [self.primary])
        healthy_alias = 'check-' + self.suffix
        self.create_model(healthy_alias, [self.backup])
        with mock_fault(8091, 503), mock_fault(8092, 200):
            status, _, headers = self.user.call('POST', '/v1/chat/completions', completion(self.alias))
            self.assertEqual(503, status)
            row = self.billing_row(headers['X-Request-ID'], self.alias)
            self.assertEqual('FAILED', row['status'])
            self.assertEqual(503, row['httpStatus'])
            self.assertEqual(0, row['consumeTokens'])
            self.assertEqual(Decimal('0'), Decimal(str(row['costAmount'])))
            self.assertEqual(self.initial, self.user.json('GET', '/api/account')['tokenBalance'])
            # The fresh route needs the complete original reservation again.
            # A missing Redis refund would produce 402 despite a correct MySQL ledger.
            status, result, headers = self.user.call(
                'POST', '/v1/chat/completions', completion(healthy_alias))
            self.assertEqual(200, status)
            self.assertEqual(13, result['usage']['total_tokens'])
            self.billing_row(headers['X-Request-ID'], healthy_alias)
            self.assertEqual(self.initial - 13, self.user.json('GET', '/api/account')['tokenBalance'])

    def test_02_429_falls_back_once_and_bills_only_successful_stream(self):
        self.create_model(self.alias, [self.primary, self.backup])
        with mock_fault(8091, 429), mock_fault(8092, 200):
            status, body, headers = self.user.call(
                'POST', '/v1/chat/completions', completion(self.alias, True))
            self.assertEqual(200, status)
            self.assertIn('data: [DONE]', body)
            self.assertEqual('true', headers['X-Fallback-Triggered'])
            self.assertEqual(self.backup['name'], headers['X-Upstream-Node'])
            events = [json.loads(line[5:].strip()) for line in body.splitlines()
                      if line.startswith('data:') and '[DONE]' not in line]
            self.assertTrue(events)
            self.assertTrue(all(event.get('model') == self.alias for event in events))
            row = self.billing_row(headers['X-Request-ID'], self.alias)
            self.assertEqual('SUCCESS', row['status'])
            self.assertTrue(row['fallbackTriggered'])
            self.assertEqual(13, row['consumeTokens'])
            self.assertEqual(Decimal('0.000071'), Decimal(str(row['costAmount'])))
            self.assertEqual(self.initial - 13, self.user.json('GET', '/api/account')['tokenBalance'])


if __name__ == '__main__':
    unittest.main(verbosity=2)
