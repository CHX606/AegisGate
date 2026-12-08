"""Validate a fresh production installation without touching the main project."""

import json
import time
from datetime import datetime, timezone

from deployment_stack import DeploymentStack, PROJECT, ROOT
from production_checks import assert_demo_disabled, assert_generation, client
from registration_checks import (assert_invalid_logins, assert_login_rate_limit, assert_password_session,
                                 assert_registration_closed, register_first_admin)


def run(stack, report):
    stack.prepare()
    print('Fresh-install project absent; starting nine isolated services.', flush=True)
    base, rows = stack.start()
    report['services'] = [{key: row.get(key) for key in ('Service', 'State', 'Health')} for row in rows]
    report['migrations'] = stack.migrations()
    print('Nine services healthy; fresh database migration succeeded.', flush=True)
    admin = client(base, stack.values['ADMIN_TOKEN'])
    credentials, report['registration'] = register_first_admin(base, stack.protect)
    assert_invalid_logins(base, credentials, stack.values['ADMIN_TOKEN'], stack.protect)
    report['sessionCookie'] = assert_password_session(base, credentials, stack.protect)
    report['passwordStorage'] = stack.assert_password_storage()
    stack.restart_trade()
    assert_registration_closed(base, credentials)
    assert_password_session(base, credentials, stack.protect)
    report['registration']['persistedAfterRestart'] = True
    assert_demo_disabled(base, admin)
    report['demoDisabled'] = True
    report['generation'] = assert_generation(base, admin)
    report['loginRateLimit'] = assert_login_rate_limit(base, credentials, stack.protect)
    report['loginRateLimit']['redisTtlMs'] = stack.login_failure_ttl()
    report['httpSmokeNote'] = ('Secure cookies require HTTPS in browsers. Only this isolated loopback '
                              'check explicitly transports its session cookie to verify CSRF; '
                              'business smoke checks use administrative headers.')
    report['passed'] = True
    print('Production identity, cookie flags, alias, generation and cost checks passed.', flush=True)


def main():
    stamp = datetime.now(timezone.utc).strftime('%Y%m%dT%H%M%SZ')
    directory = ROOT / '.cache' / 'deployment-checks' / stamp
    stack = DeploymentStack(directory)
    report = {'project': PROJECT, 'startedAt': datetime.now(timezone.utc).isoformat(), 'passed': False}
    started = time.monotonic()
    try:
        run(stack, report)
    except Exception as error:
        report['error'] = stack.redact(f'{type(error).__name__}: {error}')
    finally:
        cleanup(stack, report)
        report['elapsedSeconds'] = round(time.monotonic() - started, 3)
        path = directory / 'report.json'
        path.write_text(json.dumps(report, indent=2), encoding='utf-8')
        print(f'Report: {path}', flush=True)
    if not report['passed'] or not report.get('isolatedResourcesRemoved'):
        raise SystemExit(1)


def cleanup(stack, report):
    try:
        stack.cleanup()
        report['isolatedResourcesRemoved'] = stack.owned
    except Exception as error:
        report['cleanupError'] = stack.redact(f'{type(error).__name__}: {error}')
        report['isolatedResourcesRemoved'] = False


if __name__ == '__main__':
    main()
