# AegisGate Trade

Java 21 / Spring Boot 3.5 / MyBatis / Redisson / RabbitMQ. The root Compose entry
starts this service with persistent MySQL, Redis and RabbitMQ. The console uses
same-origin `/api/` requests through its reverse proxy.

## Management API

- `/api/admin/setup`: public first-use registration status. `/api/admin/register`
  creates the single administrator only while registration is open, then closes
  registration permanently through the database singleton constraint. Registration
  returns 201 and does not sign in automatically; there is no preconfigured owner.
- `/api/admin/session`: username/password login, session restoration and logout.
  Session cookies are HttpOnly and SameSite=Strict. Session-authenticated mutations
  require the returned `X-CSRF-Token`; CLI/internal requests retain `X-Admin-Token`.
  The internal token is not a browser login password.
- `/api/admin/channels`: channel CRUD, weighted routing metadata and a bounded
  `/probe` endpoint that calls `/v1/models` without generating paid output.
- `/api/admin/channels/{id}/models`: discovers the saved channel's model IDs using
  its encrypted API key. Requests have a five-second total deadline, a 2 MiB body
  limit and no redirects. Invalid responses and upstream failures are explicit
  errors; upstream 401/403 are reported as 502 with the upstream status in the
  message, preserving the administrator's own session.
- `/api/admin/channels/{id}/models/import`: imports selected IDs as same-name
  aliases and channel routes, with explicit input/output prices supplied by the
  administrator. Discovery does not infer prices. Existing aliases are skipped
  without changes. Every model commits independently; unexpected failures report
  committed/skipped counts and can be retried safely. Disabled channels can still
  be inspected or imported, but their routes do not serve traffic until enabled.
- `/api/admin/models`: public aliases, input/output prices in USD per million
  tokens, and one or more channel-specific upstream model names.
- `/api/admin/overview`: 1–90 UTC calendar days of totals, daily spend and model /
  channel aggregation. Prices in saved billing events are historical snapshots.
- `/api/admin/requests`: cursor-paginated filtered logs; `/export` downloads up to
  10,000 rows as CSV with formula neutralization.
- `/api/admin/tenants`: create accounts, set quota / enabled state, and rotate API
  keys. Keys are generated from 32 random bytes and shown once; only SHA-256
  hashes are persisted. Cached identity changes propagate within five seconds.
- `/api/admin/orders` and `/api/admin/system`: recent orders and gateway health.

Channel keys are encrypted with AES-256-GCM using `CONFIG_ENCRYPTION_KEY` (base64
of 32 random bytes); API responses never expose plaintext or ciphertext. Back up
this key together with the database: changing it prevents existing secrets from
being decrypted. Channel names, model aliases and pricing are persisted in MySQL.

Administrator usernames are trimmed while their original case is preserved, and require
3–32 ASCII letters, digits, underscores, dots or hyphens. Login accepts either case;
sessions display the spelling stored in MySQL. Failure counters case-fold the name so
changing case does not evade throttling. Existing usernames are not renamed. Passwords are not trimmed and must contain
8–72 UTF-8 bytes, including multibyte characters. BCrypt strength 12 hashes are
stored, never passwords. Neither hashes nor credentials are returned or logged.
Five failed logins for the same peer IP and username within 15 minutes block the
next attempt with 429; an IP also has a 30-failure window. A successful login
clears its pair and IP counters. Incorrect usernames/passwords share one 401
response. Redis failure prevents authentication. The supplied reverse proxy's
connection IP may be shared by its clients; forwarded headers are not trusted by
this limiter. Sessions record the administrator ID and username; old boolean-only
admin sessions are rejected.

## Billing and trading semantics

Billing validates token totals and exact six-decimal cost from the supplied input /
output price snapshots. Request-ID duplicates cannot debit twice; conflicting
reuse is rejected. Zero-cost failed requests are recorded as logs. Failed message
processing is retried, then retained in `billing.dead.queue` for investigation.

Tenant APIs retain voucher lookup, order creation, simulated payment and billing
pagination. The `pay` endpoint changes an owned, unexpired order to PAID; it does
not invoke a payment provider or credit tokens. SQL stock predicates, uniqueness
constraints and order CAS are authoritative; Redis reservations and SQL outbox
provide recoverable asynchronous coordination. An expiry sweep backs up RabbitMQ
TTL/DLX closure. Closed orders retain the one-user-per-activity constraint.

Batch code generation uses 8/16 workers, a 2000-task queue, caller-runs backpressure
and 2000-code MyBatis BATCH shards. Each shard commits separately with its Redis
mirror outbox event. The HTTP response waits for MySQL completion; Redis mirroring
is asynchronous. Partial commits remain after a failure; reusing that batch name
returns 409. Live gateway quota reservations are in Redis; `frozenBalance` is a
compatibility database field, not a real-time available-balance report.

## Migrations and configuration

Flyway baselines the initial schema at version 1, then loads the root
`scripts/migrations` directory as packaged `db/migration` resources. `DEMO_MODE`
sets demo-account/model/channel availability only during the management migration;
subsequent restarts do not overwrite administrator changes. Production setup and
TLS guidance are in the root README and deployment guide.
V3 adds `t_admin_user`, whose primary-key/check constraint permits only ID 1;
concurrent first registrations cannot create multiple administrators. V3 contains
no administrator seed, so the first account is created by the operator in the UI.

The deployment is designed for a single Redis instance. Redis data loss requires
reconciliation before traffic is reopened. Java replicas need distinct Snowflake
worker IDs (0–31). Admin sessions are local to an instance; use one Java instance
for the supplied deployment. Changing the TTL of existing RabbitMQ queues requires
a migration, and poison-message replay / history retention remain operational tasks.

## Development checks

From this directory with Java 21 and Maven:

```powershell
mvn -s maven-settings.xml spotless:apply
mvn -s maven-settings.xml verify
```

`verify` compiles, runs JUnit tests and checks formatting. Tests cover session and
CSRF boundaries, first registration closure, password hashing, failed-login
throttling, authenticated ciphertext handling, exact-cost validation,
request-ID idempotency, and export input safety. The root integration suite covers
real MySQL / Redis / RabbitMQ and HTTP behavior; refer to the root validation
report for the latest executed results.
