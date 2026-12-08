import json
import unittest
import uuid
from decimal import Decimal

from client import Client, admin_token, completion, eventually


class ManagementIntegration(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.admin = Client()
        cls.suffix = uuid.uuid4().hex[:10]
        channels = cls.admin.json('GET', '/api/admin/channels')
        cls.channel = next(row for row in channels if 'mock-primary' in row['baseUrl'])
        cls.alias = 'integration-' + cls.suffix
        cls.model = cls.admin.json('POST', '/api/admin/models', cls.model_body('3', '7'))
        issued = cls.admin.json('POST', '/api/admin/tenants', {
            'name': 'Integration ' + cls.suffix, 'tokenBalance': 100000, 'qpsLimit': 100,
        })
        cls.tenant = issued['tenant']
        cls.user = Client(session=True)
        cls.user.headers['Authorization'] = 'Bearer ' + issued['apiKey']
        eventually(lambda: cls.user.call('GET', '/v1/models'),
                   lambda value: value[0] == 200 and any(
                       item['id'] == cls.alias for item in value[1].get('data', [])))

    @classmethod
    def model_body(cls, input_price, output_price):
        return {'alias': cls.alias, 'displayName': 'Integration model', 'enabled': True,
                'inputPrice': input_price, 'outputPrice': output_price,
                'routes': [{'channelId': cls.channel['id'], 'upstreamModel': 'private-upstream-model'}]}

    @classmethod
    def tearDownClass(cls):
        cls.admin.json('DELETE', '/api/admin/models/' + str(cls.model['id']))
        cls.admin.json('PUT', '/api/admin/tenants/' + str(cls.tenant['id']), {
            'name': cls.tenant['name'], 'enabled': False, 'qpsLimit': 100,
        })

    def latest_logs(self):
        return self.admin.json('GET', f'/api/admin/requests?model={self.alias}&limit=100')['items']

    def test_01_nonstream_alias_price_and_historical_snapshot(self):
        status, result, headers = self.user.call('POST', '/v1/chat/completions', completion(self.alias))
        self.assertEqual(200, status)
        self.assertEqual(self.alias, result['model'])
        self.assertEqual(13, result['usage']['total_tokens'])
        request_id = headers['X-Request-ID']
        rows = eventually(self.latest_logs, lambda values: any(r['requestId'] == request_id for r in values))
        row = next(r for r in rows if r['requestId'] == request_id)
        self.assertEqual(Decimal('0.000071'), Decimal(str(row['costAmount'])))
        self.assertEqual('private-upstream-model', row['upstreamModel'])
        self.assertEqual('SUCCESS', row['status'])
        self.admin.json('PUT', '/api/admin/models/' + str(self.model['id']), self.model_body('5', '11'))
        historical = next(r for r in self.latest_logs() if r['requestId'] == request_id)
        self.assertEqual(Decimal('0.000071'), Decimal(str(historical['costAmount'])))

    def test_02_stream_alias_and_completion(self):
        status, body, _ = self.user.call('POST', '/v1/chat/completions', completion(self.alias, True))
        self.assertEqual(200, status)
        self.assertIn('data: [DONE]', body)
        events = [json.loads(line[5:].strip()) for line in body.splitlines()
                  if line.startswith('data:') and '[DONE]' not in line]
        self.assertTrue(events)
        self.assertTrue(all(event.get('model') == self.alias for event in events))

    def test_03_header_authentication_and_channel_probe(self):
        browser = Client(session=True)
        self.assertEqual(401, browser.call('GET', '/api/admin/overview')[0])
        status, _, _ = browser.call('POST', '/api/admin/session', {'token': admin_token()})
        self.assertIn(status, (400, 401))
        self.assertEqual(401, browser.call('GET', '/api/admin/session')[0])
        route = '/api/admin/channels/' + str(self.channel['id']) + '/probe'
        self.assertEqual(401, browser.call('POST', route, {})[0])
        self.assertTrue(self.admin.json('POST', route, {})['ok'])
        browser.headers['X-Admin-Token'] = 'invalid-integration-token'
        self.assertEqual(401, browser.call('GET', '/api/admin/overview')[0])

    def test_04_key_rotation_revokes_old_key(self):
        rotated = self.admin.json('POST', '/api/admin/tenants/' + str(self.tenant['id']) + '/rotate-key', {})
        eventually(lambda: self.user.call('GET', '/v1/models'), lambda value: value[0] == 401)
        self.user.headers['Authorization'] = 'Bearer ' + rotated['apiKey']
        eventually(lambda: self.user.call('GET', '/v1/models'), lambda value: value[0] == 200)

    def test_05_stats_and_csv(self):
        overview = self.admin.json('GET', '/api/admin/overview?days=7')
        self.assertGreaterEqual(overview['summary']['requests'], 2)
        self.assertGreater(Decimal(str(overview['summary']['totalCost'])), 0)
        self.assertTrue(any(row['name'] == self.alias for row in overview['byModel']))
        status, csv, headers = self.admin.call('GET', '/api/admin/requests/export?days=7')
        self.assertEqual(200, status)
        self.assertIn('text/csv', headers['Content-Type'])
        self.assertIn(self.alias, csv)

    def test_06_order_owner_isolation(self):
        order = self.user.json('POST', '/api/vouchers/1/orders', expected=201)
        repeated = self.user.json('POST', '/api/vouchers/1/orders', expected=201)
        self.assertEqual(order['orderId'], repeated['orderId'])
        self.assertEqual('PAID', self.user.json('POST', '/api/orders/' + order['orderId'] + '/pay')['status'])
        stranger = Client(session=True)
        stranger.headers['Authorization'] = 'Bearer ag-demo-key'
        self.assertEqual(404, stranger.call('GET', '/api/orders/' + order['orderId'])[0])


if __name__ == '__main__':
    unittest.main(verbosity=2)
