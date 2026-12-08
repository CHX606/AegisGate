-- Run after seed_billing.sql, with concurrent billing writers stopped.
USE aegisgate;
SET @tenant_id = 1;
SET @cursor_id = (
    SELECT id FROM t_token_billing_log
    WHERE tenant_id = @tenant_id ORDER BY id DESC LIMIT 499999, 1
);

EXPLAIN ANALYZE
SELECT * FROM t_token_billing_log
WHERE tenant_id = @tenant_id ORDER BY id DESC LIMIT 500000, 20;

EXPLAIN
SELECT id, tenant_id, consume_tokens, model_name, cost_amount
FROM t_token_billing_log
WHERE tenant_id = @tenant_id AND id < @cursor_id
ORDER BY id DESC LIMIT 20;

EXPLAIN ANALYZE
SELECT id, tenant_id, consume_tokens, model_name, cost_amount
FROM t_token_billing_log
WHERE tenant_id = @tenant_id AND id < @cursor_id
ORDER BY id DESC LIMIT 20;
