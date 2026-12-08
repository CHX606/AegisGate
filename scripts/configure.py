"""Create local deployment settings without overwriting an existing secret."""

import argparse
import base64
import secrets
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent


def existing_values(path):
    if not path.exists():
        return {}
    pairs = [line.split('=', 1) for line in path.read_text(encoding='utf-8-sig').splitlines()
             if line and not line.lstrip().startswith('#') and '=' in line]
    return {key.strip(): value.strip() for key, value in pairs}


def settings(production):
    return {
        'ADMIN_TOKEN': secrets.token_urlsafe(32) if production else 'aegis-local-example-admin',
        'CONFIG_ENCRYPTION_KEY': base64.b64encode(secrets.token_bytes(32)).decode(),
        'DB_PASSWORD': secrets.token_hex(24) if production else 'aegis-local-example-services',
        'MYSQL_ROOT_PASSWORD': secrets.token_hex(24) if production else 'aegis-local-example-db-root',
        'RABBIT_PASSWORD': secrets.token_hex(24) if production else 'aegis-local-example-services',
        'APP_BIND': '0.0.0.0' if production else '127.0.0.1',
        'APP_PORT': '3000', 'ORDER_TTL_MS': '900000',
        'DEMO_MODE': 'false' if production else 'true',
        'SESSION_COOKIE_SECURE': 'true' if production else 'false',
        'TTFT_TIMEOUT_MS': '3000', 'COOLDOWN_MS': '30000',
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--production', action='store_true',
                        help='generate strong credentials for a new deployment')
    args = parser.parse_args()
    path = ROOT / '.env'
    current = existing_values(path)
    if args.production and current:
        raise SystemExit('Production initialization requires a new .env; existing secrets were preserved.')
    desired = settings(args.production)
    additions = {key: value for key, value in desired.items() if not current.get(key)}
    if current.get('CONFIG_ENCRYPTION_KEY'):
        key = base64.b64decode(current['CONFIG_ENCRYPTION_KEY'], validate=True)
        if len(key) != 32:
            raise SystemExit('CONFIG_ENCRYPTION_KEY must decode to 32 bytes; existing value was preserved.')
    if additions:
        with path.open('a', encoding='utf-8', newline='\n') as stream:
            stream.write('\n# Generated settings; keep this file private and backed up.\n')
            stream.writelines(f'{key}={value}\n' for key, value in additions.items())
    print('Configuration ready in .env. Existing secrets were not changed.')
    if args.production:
        print('Create your administrator username and password on the first setup page.')
        print('ADMIN_TOKEN in .env is reserved for internal APIs and operations scripts.')


if __name__ == '__main__':
    main()
