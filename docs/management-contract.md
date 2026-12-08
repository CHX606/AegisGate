# Management implementation contract

This phase supersedes the first implementation's no-build/no-tests/no-console
restriction. User requests a complete locally usable project, admin UI, cost
statistics, model aliases, and deployment readiness. Build, lint, focused tests,
real startup and integration validation are authorized. Do not deploy to a remote
host or publish a repository without a target. Existing code must be reused.

## UI / auth

React + TypeScript + Vite, Ant Design, Recharts, lucide-react. Chinese admin UI,
nav: overview, models, channels, requests, tenants/API keys, store, orders, playground.
The store at `/store` is intentionally an empty product page for now. No products,
payment integration, quota fulfillment or new backend commerce API are added by
this UI change. The existing order page is labeled “订单管理”.
nginx serves console :3000 and proxies `/api/` to trade:8081, `/v1/` to gateway:8080.
No API credentials in source, browser localStorage, URLs or request logs.
Initial setup `GET /api/admin/setup` returns `{registrationOpen}`. Exactly one
administrator can register through `POST /api/admin/register` with `{username,password}`;
success is HTTP 201 `{registered:true,username}` without automatic login. Once
registered, the endpoint returns 403. Registration does not create tenant API keys.
Admin login `POST /api/admin/session` body `{username,password}` creates HttpOnly
SameSite=Strict session cookie. Response `{authenticated:true,csrfToken,username}`;
GET restores session, DELETE logs out. Mutating session calls use `X-CSRF-Token`.
The former `{token}` browser login is rejected. Passwords are stored as BCrypt
hashes at strength 12 via Spring Security Crypto, never as plaintext or reversible
encryption. Username is trimmed and its original case is preserved, 3..32 ASCII
`[A-Za-z0-9_.-]`; login compares usernames case-insensitively. Failure counters
case-fold usernames so case variations cannot bypass the per-account limit. Password is
8..72 UTF-8 bytes and is not trimmed. No default username/password is seeded.
Existing `X-Admin-Token` remains supported for CLI and internal service calls.
UI holds csrfToken in memory, fetch credentials same-origin. API keys issued by
tenant creation/rotation are displayed once only. All IDs serialize as strings.

## Canonical schema (Java agent owns migrations)

Java Flyway migrates existing initial schema (baseline version 1). V2 adds:

- `t_gateway_channel`: id BIGINT auto PK, name VARCHAR(64) unique,
  base_url VARCHAR(255), api_key_ciphertext TEXT NULL, weight INT,
  enabled BOOLEAN, created_at/updated_at DATETIME(6).
- `t_model_alias`: id BIGINT auto PK, alias VARCHAR(128) unique,
  display_name VARCHAR(128), input_price DECIMAL(18,6), output_price DECIMAL(18,6),
  enabled BOOLEAN, created_at/updated_at DATETIME(6).
- `t_model_route`: id BIGINT auto PK, model_id BIGINT, channel_id BIGINT,
  upstream_model VARCHAR(128), UNIQUE(model_id,channel_id), FKs.
- t_tenant_account adds `name VARCHAR(128)`, `enabled BOOLEAN` defaults true.
- t_token_billing_log adds `upstream_model VARCHAR(128)`,
  `input_price DECIMAL(18,6)`, `output_price DECIMAL(18,6)`, `currency CHAR(3)` USD,
  `status VARCHAR(16)` SUCCESS/FAILED/CANCELLED/INCOMPLETE/RECOVERED,
  `http_status INT`, `latency_ms BIGINT`, `ttft_ms BIGINT`, `error_code VARCHAR(64)`.
  Index (created_at,id), plus (model_name,created_at) for stats/log filtering.

V3 adds `t_admin_user` with singleton `id=1`, unique username, BCrypt password_hash
and created_at. The database constraint allows only one first registration even
when requests race. No rows are seeded; main-instance registration is left to
the owner. Authentication tests create users only in isolated disposable stacks.

Prices mean USD per 1,000,000 input/output tokens. Cost is rounded to 6 decimal
places. Save price snapshots with every event so editing model prices never
rewrites historical spend. Failed requests before output record zero usage/cost.
Seed demo-model with 1 input / 2 output per million, three mock channels and routes.

Channel secret format: AES-256-GCM via standard library; `CONFIG_ENCRYPTION_KEY`
is base64 of exactly 32 random bytes. Stored ciphertext base64(nonce12 + ciphertext
with GCM tag), AAD empty. Java encrypts and Go decrypts. GET responses expose
only `hasApiKey: boolean`; blank apiKey during update preserves existing secret;
`clearApiKey:true` explicitly removes it. No secret echo or error logging.

## Admin API response shapes

All lists return direct arrays unless stated. Errors `{error:string}`.

- GET/POST `/api/admin/channels`, PUT/DELETE `/{id}`.
  body `{name,baseUrl,apiKey?,clearApiKey?,weight,enabled}`.
  row `{id,name,baseUrl,hasApiKey,weight,enabled,createdAt,updatedAt}`.
- POST `/api/admin/channels/{id}/probe`: bounded GET baseUrl + `/v1/models`
  with secret header. Result `{ok,status,latencyMs,message}`. No paid generation.
- GET `/api/admin/channels/{id}/models`: authenticated discovery using the saved
  encrypted channel credential; `{models:[{id,ownedBy}],count,latencyMs}`.
  Five-second whole-request deadline, 2 MiB response bound, no redirects. Upstream
  errors use gateway errors with the upstream status described, not a false empty list.
- POST `/api/admin/channels/{id}/models/import`: body
  `{modelIds:[string],inputPrice:string,outputPrice:string}` (up to 200 IDs).
  Returns `{importedCount,skippedCount,imported:[aliases],skipped:[aliases]}`.
  Creates same-name aliases and routes to this channel; existing aliases are
  skipped without changing routing or prices. Each model is committed separately;
  unexpected errors report already committed counts, and retries skip existing rows.
- GET/POST `/api/admin/models`, PUT/DELETE `/{id}`.
  body/row `{id?,alias,displayName,inputPrice,outputPrice,enabled,
  routes:[{channelId,upstreamModel}]}`; all decimal values strings accepted.
- GET `/api/admin/overview?days=7` (days1..90):
  `{summary:{requests,promptTokens,completionTokens,totalTokens,totalCost,
  successRate,avgLatencyMs,avgTtftMs},daily:[{date,requests,totalTokens,totalCost}],
  byModel:[{name,requests,totalTokens,totalCost}],
  byChannel:[{name,requests,totalTokens,totalCost}]}`. Decimal totals strings.
- GET `/api/admin/requests?limit=20&cursor=<id>&model=&status=&tenantId=&days=7`:
  `{items:[{id,requestId,tenantId,modelName,upstreamModel,upstreamNode,
  promptTokens,completionTokens,consumeTokens,costAmount,currency,status,httpStatus,
  latencyMs,ttftMs,fallbackTriggered,errorCode,createdAt}],nextCursor}`.
- GET `/api/admin/requests/export?days=7`: CSV bounded 10000 latest rows; same
  filters as requests; escape formula cells. UI download with cookie auth.
- GET `/api/admin/tenants`: `[{id,name,enabled,tokenBalance,qpsLimit,...}]`.
- POST `/api/admin/tenants`: `{name,tokenBalance,qpsLimit}`, returns
  `{tenant:{...},apiKey:<shown once>}`.
- PUT `/api/admin/tenants/{id}`: `{name,enabled,qpsLimit}`.
- POST `/api/admin/tenants/{id}/rotate-key`: `{apiKey:<shown once>}`.
  Keep existing quota endpoint. No balance top-up UI this phase: quota creation
  and usage tracking sufficient; do not build unsafe cross-store balance edits.
- GET `/api/admin/orders?limit=50`: latest orders with existing DTO fields.
- GET `/api/admin/system`: `{gateway:{...},nodes:[...],...}` from Go's admin
  nodes and readiness endpoint, no secret. Accept graceful unavailable state.

## Gateway integration

Go loads enabled channels/aliases/routes from MySQL, preserving healthy state
between refreshes; refresh every 5s. SQL schema is canonical above. Reject unknown
aliases with 404. Replace only payload.model per route; response model stays
public alias (SSE and JSON). GET `/v1/models` uses tenant auth and returns OpenAI
model list. Support stream:false as well as existing SSE. Supply Bearer channel
key upstream; never tenant key. `/internal/nodes` remains X-Admin-Token protected.

New tenants and key rotation must work without restart: invalidate metadata cache,
refresh Bloom safely (cannot indefinitely reject newly issued key). Tenant disabled
or old key cached must become unusable within documented short cache TTL <=5s.
Go retains Redis balance ownership; Java never directly resets live balances.

Billing event adds camelCase versions of new columns; Java consumer stores both
success and zero-cost failure events idempotently. Existing fields kept. Go uses
shopspring/decimal or equivalent mature exact decimal math. Recovery preserves
the pricing snapshot in reservation metadata. HTTP status and error codes must
describe actual outcomes, never raw upstream bodies or prompts/secrets.

## Ownership

- Java agent: trade-java/**, scripts/migrations/** only. Flyway migrations copied
  from scripts/migrations by Dockerfile or use Maven resource config; keep schema
  in one place. Never edit init_db.sql without coordinating root.
- Go agent: gateway-go/**, scripts/lua/** only.
- Console agent: console-web/**, docs/open-source-references.md only.
- Root: compose/bootstrap/tests-integration/docs, shared runtime and coordination.

All source files <=300 lines, functions <=40 lines, nesting<=3. Meaningful tests
for price accounting, alias routing, API isolation and state transitions; do not
mirror implementation in tests. Agents may use Docker tooling, coordinate shared
services, avoid stopping other agents' services or changing machine settings.
