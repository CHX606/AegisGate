"""Exercise management mutations using isolated, cleaned-up integration resources."""

import json
import re
import subprocess
import unittest
import uuid

from client import Client, ROOT, completion, eventually


def compose_exec(service, arguments, stdin=None):
    result = subprocess.run(
        ['docker', 'compose', 'exec', '-T', service, *arguments],
        input=stdin, text=True, encoding='utf-8', capture_output=True,
        cwd=ROOT, timeout=30, check=False,
    )
    if result.returncode:
        raise AssertionError(f'Compose operation on {service} failed ({result.returncode})')
    return result.stdout.strip()


def sql(statement):
    command = 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" "$MYSQL_DATABASE" -N -B'
    return compose_exec('mysql', ['sh', '-c', command], statement)


def identifier(value):
    text = str(value)
    if not re.fullmatch(r'[1-9][0-9]{0,18}', text) or int(text) > 9223372036854775807:
        raise AssertionError('Expected a positive signed BIGINT identifier')
    return text


class AdminOperationsIntegration(unittest.TestCase):
    def setUp(self):
        self.admin = Client()
        self.suffix = uuid.uuid4().hex[:10]

    def create_tenant(self):
        issued = self.admin.json('POST', '/api/admin/tenants', {
            'name': 'Admin operations ' + self.suffix,
            'tokenBalance': 100000, 'qpsLimit': 100,
        })
        tenant = issued['tenant']
        self.addCleanup(self.set_tenant_enabled, tenant, False)
        user = Client(session=True)
        user.headers['Authorization'] = 'Bearer ' + issued['apiKey']
        eventually(lambda: user.call('GET', '/v1/models'), lambda value: value[0] == 200)
        return tenant, user

    def set_tenant_enabled(self, tenant, enabled):
        return self.admin.json('PUT', '/api/admin/tenants/' + str(tenant['id']), {
            'name': tenant['name'], 'qpsLimit': 100, 'enabled': enabled,
        })

    def create_channel(self, secret=None):
        body = {'name': 'admin-ops-' + self.suffix, 'baseUrl': 'http://mock-primary:8090',
                'weight': 7, 'enabled': True}
        if secret is not None:
            body['apiKey'] = secret
        channel = self.admin.json('POST', '/api/admin/channels', body)
        self.addCleanup(self.admin.json, 'DELETE', '/api/admin/channels/' + str(channel['id']))
        return channel, body

    def test_channel_secret_preserve_clear_and_probe(self):
        secret = 'integration-only-' + self.suffix
        channel, body = self.create_channel(secret)
        channel_id = identifier(channel['id'])
        path = '/api/admin/channels/' + channel_id
        self.assertTrue(channel['hasApiKey'])
        self.assertNotIn(secret, json.dumps(channel))
        self.assertNotIn('apiKeyCiphertext', channel)
        fingerprint = sql(f'SELECT SHA2(api_key_ciphertext,256) FROM t_gateway_channel WHERE id={channel_id};')
        self.assertRegex(fingerprint, r'^[0-9a-f]{64}$')
        updated = self.admin.json('PUT', path, {**body, 'apiKey': '', 'weight': 9})
        self.assertEqual(9, updated['weight'])
        self.assertTrue(updated['hasApiKey'])
        self.assertEqual(fingerprint, sql(
            f'SELECT SHA2(api_key_ciphertext,256) FROM t_gateway_channel WHERE id={channel_id};'))
        listed = next(row for row in self.admin.json('GET', '/api/admin/channels')
                      if row['id'] == channel['id'])
        self.assertNotIn(secret, json.dumps(listed))
        self.assertNotIn('apiKeyCiphertext', listed)
        self.assertTrue(self.admin.json('POST', path + '/probe', {})['ok'])
        cleared = self.admin.json('PUT', path, {**body, 'apiKey': '', 'clearApiKey': True})
        self.assertFalse(cleared['hasApiKey'])
        self.assertEqual('1', sql(
            f'SELECT api_key_ciphertext IS NULL FROM t_gateway_channel WHERE id={channel_id};'))
        self.assertTrue(self.admin.json('POST', path + '/probe', {})['ok'])

    def test_model_update_disable_and_reenable(self):
        channel, _ = self.create_channel()
        alias = 'admin-ops-' + self.suffix
        body = {'alias': alias, 'displayName': 'Before update', 'enabled': True,
                'inputPrice': '1', 'outputPrice': '2',
                'routes': [{'channelId': channel['id'], 'upstreamModel': 'first-model'}]}
        model = self.admin.json('POST', '/api/admin/models', body)
        path = '/api/admin/models/' + str(model['id'])
        self.addCleanup(self.admin.json, 'DELETE', path)
        _, user = self.create_tenant()
        eventually(lambda: user.json('GET', '/v1/models'),
                   lambda value: any(item['id'] == alias for item in value['data']))
        disabled = self.admin.json('PUT', path, {**body, 'enabled': False})
        self.assertFalse(disabled['enabled'])
        eventually(lambda: user.json('GET', '/v1/models'),
                   lambda value: all(item['id'] != alias for item in value['data']))
        self.assertEqual(404, user.call('POST', '/v1/chat/completions', completion(alias))[0])
        replacement = {**body, 'displayName': 'After update', 'inputPrice': '4', 'outputPrice': '8',
                       'routes': [{'channelId': channel['id'], 'upstreamModel': 'second-model'}]}
        updated = self.admin.json('PUT', path, replacement)
        self.assertEqual('After update', updated['displayName'])
        self.assertEqual('second-model', updated['routes'][0]['upstreamModel'])
        eventually(lambda: user.json('GET', '/v1/models'),
                   lambda value: any(item['id'] == alias for item in value['data']))
        self.assertEqual(alias, user.json('POST', '/v1/chat/completions', completion(alias))['model'])

    def test_tenant_disable_revokes_both_services(self):
        tenant, user = self.create_tenant()
        self.assertEqual(200, user.call('GET', '/api/account')[0])
        self.assertFalse(self.set_tenant_enabled(tenant, False)['enabled'])
        self.assertEqual(401, user.call('GET', '/api/account')[0])
        eventually(lambda: user.call('GET', '/v1/models'), lambda value: value[0] == 401)
        self.assertTrue(self.set_tenant_enabled(tenant, True)['enabled'])
        self.assertEqual(200, user.call('GET', '/api/account')[0])
        eventually(lambda: user.call('GET', '/v1/models'), lambda value: value[0] == 200)

    def test_voucher_batch_crosses_shard_boundary_and_rejects_reuse(self):
        batch = 'admin_ops_' + self.suffix
        self.addCleanup(self.cleanup_batch, batch)
        result = self.admin.json('POST', '/api/admin/voucher-batches', {'batchNo': batch, 'count': 2001})
        self.assertEqual(batch, result['batchNo'])
        self.assertEqual(2001, result['count'])
        self.assertEqual(2, result['shards'])
        self.assertEqual('2001\t2', sql(
            f"SELECT COUNT(*),COUNT(DISTINCT shard_key) FROM t_voucher_batch_code WHERE batch_no='{batch}';"))
        self.admin.json('POST', '/api/admin/voucher-batches', {'batchNo': batch, 'count': 2001}, expected=409)
        eventually(lambda: self.batch_mirror_count(batch), lambda count: count == '2')
        self.assertEqual('2000', compose_exec('redis', ['redis-cli', 'HLEN', f'ag:batch:{batch}:0']))
        self.assertEqual('1', compose_exec('redis', ['redis-cli', 'HLEN', f'ag:batch:{batch}:1']))

    def batch_mirror_count(self, batch):
        return sql("SELECT COUNT(*) FROM t_outbox_event WHERE published_at IS NOT NULL "
                   f"AND event_key IN ('batch:{batch}:0','batch:{batch}:1');")

    def cleanup_batch(self, batch):
        if not re.fullmatch(r'admin_ops_[0-9a-f]{10}', batch):
            raise AssertionError('Refusing to clean an unowned batch')
        eventually(lambda: compose_exec('redis', ['redis-cli', 'EXISTS', f'ag:batch:lock:{batch}']),
                   lambda value: value == '0')
        keys = f"('batch:{batch}:0','batch:{batch}:1')"
        eventually(lambda: sql('SELECT COUNT(*) FROM t_outbox_event WHERE published_at IS NULL '
                               f'AND event_key IN {keys};'), lambda count: count == '0')
        sql('START TRANSACTION; '
            f"DELETE FROM t_voucher_batch_code WHERE batch_no='{batch}'; "
            f'DELETE FROM t_outbox_event WHERE event_key IN {keys}; COMMIT;')
        compose_exec('redis', ['redis-cli', 'DEL', f'ag:batch:{batch}:0', f'ag:batch:{batch}:1'])

    def test_expired_order_closes_and_restores_inventory(self):
        tenant, user = self.create_tenant()
        stock = int(sql('SELECT stock FROM t_voucher_seckill WHERE id=1;'))
        eventually(lambda: user.json('GET', '/api/vouchers/1'), lambda row: row['stock'] == stock)
        order = user.json('POST', '/api/vouchers/1/orders', expected=201)
        order_id = identifier(order['orderId'])
        tenant_id = identifier(tenant['id'])
        self.addCleanup(self.expire_order, order_id, tenant_id)
        self.assertEqual('UNPAID', order['status'])
        eventually(lambda: user.json('GET', '/api/vouchers/1'), lambda row: row['stock'] == stock - 1)
        self.assertEqual('1', self.expire_order(order_id, tenant_id))
        eventually(lambda: user.json('GET', '/api/orders/' + order_id),
                   lambda row: row['status'] == 'CLOSED', timeout=45)
        eventually(lambda: user.json('GET', '/api/vouchers/1'), lambda row: row['stock'] == stock)
        eventually(lambda: compose_exec('redis', ['redis-cli', 'GET', 'ag:{voucher:1}:stock']),
                   lambda value: value == str(stock))
        self.assertEqual(409, user.call('POST', '/api/orders/' + order_id + '/pay')[0])
        self.assertEqual(order_id, user.json('POST', '/api/vouchers/1/orders', expected=201)['orderId'])

    def expire_order(self, order_id, tenant_id):
        order_id, tenant_id = identifier(order_id), identifier(tenant_id)
        return sql('UPDATE t_voucher_order SET created_at=UTC_TIMESTAMP(6)-INTERVAL 16 MINUTE '
                   f"WHERE order_id={order_id} AND user_id={tenant_id} AND status='UNPAID'; "
                   'SELECT ROW_COUNT();')


if __name__ == '__main__':
    unittest.main(verbosity=2)
