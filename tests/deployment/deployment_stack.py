"""Isolated Compose lifecycle for the fresh-install acceptance check."""

import json
import os
import subprocess
import sys
import time
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'scripts'))
from configure import settings


PROJECT = 'aegisgate-install-check'
SERVICES = ('mysql', 'redis', 'rabbitmq', 'mock-primary', 'mock-backup',
            'mock-fallback', 'trade', 'gateway', 'console')


def json_rows(output):
    if output.lstrip().startswith('['):
        return json.loads(output)
    return [json.loads(line) for line in output.splitlines() if line.strip()]


class DeploymentStack:
    def __init__(self, directory):
        self.directory = directory
        self.directory.mkdir(parents=True, exist_ok=True)
        self.values = settings(True)
        self.values['APP_BIND'] = '127.0.0.1'
        self.environment = {**os.environ, **self.values}
        self.base = ['docker', 'compose', '--project-directory', str(ROOT),
                     '--env-file', str(directory / 'install.env'), '-p', PROJECT,
                     '-f', str(ROOT / 'docker-compose.yml'),
                     '-f', str(directory / 'override.yml')]
        self.owned = False
        self.log = directory / 'compose.log'
        self.private_values = []

    def protect(self, *values):
        self.private_values.extend(value for value in values if value)

    def redact(self, text):
        for key, value in self.values.items():
            if key.endswith(('TOKEN', 'PASSWORD', 'KEY')) and value:
                text = text.replace(value, '[REDACTED]')
        for value in self.private_values:
            text = text.replace(value, '[REDACTED]')
        return text

    def command(self, arguments, timeout=360, check=True):
        result = subprocess.run(arguments, cwd=ROOT, env=self.environment,
                                capture_output=True, text=True, encoding='utf-8',
                                errors='replace', timeout=timeout)
        with self.log.open('a', encoding='utf-8') as stream:
            stream.write(self.redact(result.stdout + result.stderr) + '\n')
        if check and result.returncode:
            raise RuntimeError(f'Command failed with exit {result.returncode}; see {self.log}')
        return result.stdout.strip()

    def assert_absent(self):
        for kind, args in [('containers', ['ps', '-a']), ('volumes', ['volume', 'ls']),
                           ('networks', ['network', 'ls'])]:
            output = self.command(['docker', *args, '--filter',
                                   f'label=com.docker.compose.project={PROJECT}', '--format', '{{json .}}'])
            if output:
                raise RuntimeError(f'{PROJECT} has existing {kind}; nothing was changed')

    def prepare(self):
        self.assert_absent()
        images = self.images()
        env_file = self.directory / 'install.env'
        env_file.write_text(''.join(f'{k}={v}\n' for k, v in self.values.items()), encoding='utf-8')
        lines = ['services:']
        for service in SERVICES:
            lines.extend([f'  {service}:', f'    image: {images[service]}', '    pull_policy: never'])
            ports = '!override ["127.0.0.1::80"]' if service == 'console' else '!reset []'
            lines.append(f'    ports: {ports}')
        (self.directory / 'override.yml').write_text('\n'.join(lines) + '\n', encoding='utf-8')

    def images(self):
        images = {}
        for service in SERVICES:
            output = self.command(['docker', 'compose', '-p', 'aegisgate', 'config', '--images', service])
            references = output.splitlines()
            application_image = 'aegisgate-' + service
            reference = application_image if application_image in references else references[0]
            if len(references) != 1 and reference != application_image:
                raise RuntimeError(f'Expected exactly one configured image for {service}')
            inspected = self.command(['docker', 'image', 'inspect', reference, '--format', '{{.Id}}'])
            image_id = inspected.removeprefix('sha256:')
            if len(image_id) != 64 or any(char not in '0123456789abcdef' for char in image_id):
                raise RuntimeError(f'Expected exactly one existing image for {service}')
            images[service] = 'sha256:' + image_id
        return images

    def start(self):
        self.owned = True
        self.command(self.base + ['up', '-d', '--no-build', '--wait', '--wait-timeout', '300'])
        rows = json_rows(self.command(self.base + ['ps', '--format', 'json']))
        if {row['Service'] for row in rows} != set(SERVICES):
            raise AssertionError('Fresh installation did not start all nine services')
        if any(row.get('Health') != 'healthy' for row in rows):
            raise AssertionError('At least one fresh-install service is unhealthy')
        self.assert_ports(rows)
        address = self.command(self.base + ['port', 'console', '80'])
        return 'http://' + address, rows

    def assert_ports(self, rows):
        for row in rows:
            published = [port for port in row.get('Publishers', []) or [] if port.get('PublishedPort')]
            if row['Service'] != 'console' and published:
                raise AssertionError(f"Unexpected published port on {row['Service']}")
            if row['Service'] == 'console' and any(port['URL'] != '127.0.0.1' for port in published):
                raise AssertionError('Acceptance console must bind loopback only')

    def migrations(self):
        query = 'SELECT version,success FROM flyway_schema_history ORDER BY installed_rank'
        output = self.sql(query)
        rows = [line.split('\t') for line in output.splitlines()]
        if ['3', '1'] not in rows or any(row[1] != '1' for row in rows):
            raise AssertionError('Fresh-install Flyway migrations were not successful')
        return [{'version': row[0], 'success': row[1] == '1'} for row in rows]

    def sql(self, query):
        shell = 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" "$MYSQL_DATABASE" -BN -e "$1"'
        return self.command(self.base + ['exec', '-T', 'mysql', 'sh', '-c', shell, '--', query])

    def assert_password_storage(self):
        query = ("SELECT COUNT(*)=1 AND COALESCE(MIN(CHAR_LENGTH(password_hash)=60 AND "
                 "password_hash REGEXP '^[$]2[aby][$]12[$][./A-Za-z0-9]{53}$'),0) FROM t_admin_user")
        if self.sql(query) != '1':
            raise AssertionError('Administrator password is not stored as a single BCrypt12 hash')
        return {'singleAdministrator': True, 'algorithm': 'BCrypt', 'strength': 12, 'plaintext': False}

    def restart_trade(self):
        self.command(self.base + ['restart', 'trade'], timeout=90)
        deadline = time.monotonic() + 120
        while time.monotonic() < deadline:
            rows = json_rows(self.command(self.base + ['ps', '--format', 'json', 'trade']))
            if len(rows) == 1 and rows[0].get('Health') == 'healthy':
                return
            time.sleep(2)
        raise AssertionError('Isolated trade service failed to become healthy after restart')

    def login_failure_ttl(self):
        script = ("local found={}; local cursor='0'; repeat "
                  "local page=redis.call('SCAN',cursor,'MATCH','ag:admin:login:pair:*','COUNT',100); "
                  "cursor=page[1]; for _,key in ipairs(page[2]) do "
                  "if redis.call('GET',key)=='5' then table.insert(found,redis.call('PTTL',key)); end; "
                  "end; until cursor=='0'; return found")
        output = self.command(self.base + ['exec', '-T', 'redis', 'redis-cli', '--raw', 'EVAL', script, '0'])
        ttls = [int(value) for value in output.splitlines() if value.strip()]
        if len(ttls) != 1 or not 0 < ttls[0] <= 900000:
            raise AssertionError('Five failed sign-ins must retain a positive, bounded Redis TTL')
        return ttls[0]

    def cleanup(self):
        if not self.owned:
            return
        try:
            self.command(self.base + ['logs', '--no-color', '--tail', '150'], timeout=60, check=False)
        finally:
            self.command(self.base + ['down', '-v', '--remove-orphans', '--timeout', '15'], timeout=120)
        self.assert_absent()
        (self.directory / 'install.env').unlink(missing_ok=True)
