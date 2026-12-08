#!/usr/bin/env sh
set -eu
cd "$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
python3 scripts/configure.py "$@"
docker compose up -d --build --wait --wait-timeout 240
printf 'AegisGate is ready. Open the configured APP_PORT (default http://localhost:3000).\n'
