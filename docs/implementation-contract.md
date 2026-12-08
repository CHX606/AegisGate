# AegisGate implementation contract

The current management/product contract is in `management-contract.md`; it
supersedes this initial service-boundary reference, including no-test restrictions.
This file fixes the integration boundaries for the first implementation. Demo
credentials are public fixtures, never production secrets. All API ports bind
to localhost in Compose by default. The web console is implemented in the current phase.

## Services

- `gateway` :8080, Go / Gin, `POST /v1/chat/completions` (stream only),
  `GET /healthz`, `GET /readyz`, `GET /internal/nodes` (admin token).
- `trade` :8081, Java 21 / Spring Boot 3 / MyBatis / Redisson.
- `mock-primary`, `mock-backup`, `mock-fallback` :8090, same OpenAI-compatible
  SSE protocol. Fault controls belong to the mock, never arbitrary proxy targets.
- MySQL 8.4, Redis 7.4 (AOF), RabbitMQ 4.1 with durable exchanges/queues.

## Demo identity

Tenant ID `1`, API key `ag-demo-key`, SHA-256 hex stored in MySQL.
Admin token defaults to `aegis-local-example-admin` for localhost demos.
Tenant starts with 1000000 token units, 100 requests per 1000ms window.
Voucher ID `1`, initial stock `100`, activity active until 2035.

## Database / shared keys

Database `aegisgate`; user/password `aegisgate` / `aegis-local-example-services`.
Redis has no password on the isolated Compose network. Rabbit user/password
`aegisgate` / `aegis-local-example-services`, vhost `/`.

Tables (SQL column names are canonical):

- `t_tenant_account`: id BIGINT PK, api_key_hash CHAR(64) UNIQUE,
  token_balance BIGINT, frozen_balance BIGINT DEFAULT 0, qps_limit INT,
  version INT DEFAULT 0.
- `t_voucher_seckill`: id BIGINT PK, title VARCHAR(128), stock INT,
  start_time DATETIME(6), end_time DATETIME(6), version INT DEFAULT 0.
- `t_voucher_order`: order_id BIGINT PK, user_id BIGINT, voucher_id BIGINT,
  status VARCHAR(16) (`UNPAID`, `PAID`, `CLOSED`), version INT DEFAULT 0,
  created_at DATETIME(6), UNIQUE(user_id, voucher_id).
- `t_voucher_batch_code`: id BIGINT AUTO_INCREMENT PK, batch_no VARCHAR(64),
  code VARCHAR(64) UNIQUE, shard_key INT, status VARCHAR(16) DEFAULT 'NEW'.
- `t_token_billing_log`: id BIGINT AUTO_INCREMENT PK, request_id VARCHAR(64)
  UNIQUE, tenant_id BIGINT, model_name VARCHAR(128), prompt_tokens BIGINT,
  completion_tokens BIGINT, consume_tokens BIGINT, cost_amount DECIMAL(18,6),
  upstream_node VARCHAR(64), fallback_triggered BOOLEAN, created_at DATETIME(6).
  Covering index `(tenant_id,id DESC,consume_tokens,model_name,cost_amount)`.
- `t_outbox_event`: id BIGINT AUTO_INCREMENT PK, event_key VARCHAR(128) UNIQUE,
  event_type VARCHAR(32), payload TEXT, created_at DATETIME(6),
  published_at DATETIME(6) NULL. Used by Java for durable post-commit delivery.

Go owns tenant Redis balances and reservation lifecycle:
`ag:{tenant:<id>}:balance`, `ag:{tenant:<id>}:rate`,
`ag:{tenant:<id>}:reservation:<requestId>`.
Java must NOT overwrite these with periodic MySQL snapshots.
Java owns voucher stock/buyer keys, and its Lua scripts are in Java resources.
Core shared Lua is stored in `/app/scripts/lua` inside gateway container.

## Billing wire format

Exchange `billing.exchange`, routing key `billing.usage`, queue `billing.usage.queue`.
JSON camelCase: `requestId` (UUID), `tenantId` (number), `modelName` (string),
`promptTokens` (number), `completionTokens` (number), `consumeTokens` (number),
`costAmount` (decimal string), `upstreamNode` (string),
`fallbackTriggered` (boolean). MySQL sets created_at itself.
Java commits insertion + account debit in one transaction; duplicate request IDs
must not debit twice. Go uses Redis Streams as its settlement outbox and publishes
with RabbitMQ confirms before acknowledging the stream entry.

## API conventions

Tenant endpoints use `Authorization: Bearer ag-demo-key`; administrative endpoints
use `X-Admin-Token: aegis-local-example-admin`. Controllers MUST derive billing tenant/user ID
from authenticated tenant data, never trust a caller-supplied tenant/user ID.

Trade routes:

- `GET /api/account`: current MySQL account view (async billing can lag).
- `GET /api/vouchers/{id}`: activity info via cache-aside.
- `POST /api/vouchers/{id}/orders`: atomic stock reservation + durable order;
  return orderId as a JSON string (JavaScript integer safety).
- `GET /api/orders/{orderId}`; `POST /api/orders/{orderId}/pay`.
- `GET /api/billing?cursor=<id>&limit=20`: seek pagination, returns
  `{items:[...],nextCursor:"..."|null}`. IDs serialize safely as strings.
- `GET /api/billing/offset?offset=0&limit=20`: comparison endpoint.
- `PUT /api/admin/tenants/{id}/quota`: body `{qpsLimit:100}`; database first,
  invalidate `ag:tenant:<sha256hex>` cache. Admin token required.
- `POST /api/admin/voucher-batches`: body `{batchNo:"demo",count:10000}`;
  synchronous batch completion summary; admin token required.
- `GET /actuator/health`: health only, no credential/config details.

Trade environment: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `REDIS_HOST`,
`REDIS_PORT`, `RABBIT_HOST`, `RABBIT_PORT`, `RABBIT_USER`, `RABBIT_PASSWORD`,
`ADMIN_TOKEN`, `ORDER_TTL_MS` (default 900000), `SNOWFLAKE_WORKER_ID`.
Gateway environment: `LISTEN_ADDR`, `MYSQL_DSN`, `REDIS_ADDR`, `RABBIT_URL`,
`ADMIN_TOKEN`, `LUA_DIR`, `UPSTREAMS` (JSON array of name/url/weight),
`TTFT_TIMEOUT_MS` (default 3000), `COOLDOWN_MS` (default 30000).

## Delivery constraints

Source files <=300 lines, functions <=40 lines, nesting <=3. Prefer existing
libraries over custom framework primitives. No fabricated benchmark numbers or
claims of true socket zero-copy for parsed SSE. Build, tests and live acceptance
are required in the current management/product phase.
