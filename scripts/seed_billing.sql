-- Explicit benchmark fixture only; NOT mounted into automatic initialization.
-- Adds up to 1,000,000 rows for tenant 1, idempotently by request_id.
-- These synthetic rows do not debit account balances or represent paid usage.
USE aegisgate;
SET time_zone = '+00:00';

START TRANSACTION;
INSERT INTO t_token_billing_log (
    request_id, tenant_id, model_name, prompt_tokens, completion_tokens,
    consume_tokens, cost_amount, upstream_node, fallback_triggered, created_at
)
WITH digits AS (
    SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3
    UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6
    UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
), numbers AS (
    SELECT a.d + b.d * 10 + c.d * 100 + d.d * 1000
           + e.d * 10000 + f.d * 100000 AS n
    FROM digits a CROSS JOIN digits b CROSS JOIN digits c
    CROSS JOIN digits d CROSS JOIN digits e CROSS JOIN digits f
)
SELECT CONCAT('benchmark-', LPAD(n, 7, '0')), 1, 'mock-model', 20, 80,
       100, 0.000100, 'benchmark-fixture', FALSE,
       TIMESTAMP('2026-01-01 00:00:00') + INTERVAL n SECOND
FROM numbers
WHERE NOT EXISTS (
    SELECT 1 FROM t_token_billing_log existing
    WHERE existing.request_id = CONCAT('benchmark-', LPAD(n, 7, '0'))
);
COMMIT;
ANALYZE TABLE t_token_billing_log;

-- Compare these plans before claiming any latency improvement.
EXPLAIN SELECT * FROM t_token_billing_log
WHERE tenant_id = 1 ORDER BY id DESC LIMIT 500000, 20;

SET @billing_cursor = (
    SELECT id FROM t_token_billing_log
    WHERE tenant_id = 1 ORDER BY id DESC LIMIT 499999, 1
);
EXPLAIN SELECT id, tenant_id, consume_tokens, model_name, cost_amount
FROM t_token_billing_log
WHERE tenant_id = 1 AND id < @billing_cursor
ORDER BY id DESC LIMIT 20;
