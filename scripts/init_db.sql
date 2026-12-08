USE aegisgate;
SET time_zone = '+00:00';

CREATE TABLE IF NOT EXISTS t_tenant_account (
    id BIGINT NOT NULL PRIMARY KEY,
    api_key_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    token_balance BIGINT NOT NULL,
    frozen_balance BIGINT NOT NULL DEFAULT 0,
    qps_limit INT NOT NULL DEFAULT 100,
    version INT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_tenant_api_key_hash (api_key_hash),
    CONSTRAINT ck_tenant_frozen CHECK (frozen_balance >= 0),
    CONSTRAINT ck_tenant_qps CHECK (qps_limit > 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS t_voucher_seckill (
    id BIGINT NOT NULL PRIMARY KEY,
    title VARCHAR(128) NOT NULL,
    stock INT NOT NULL,
    start_time DATETIME(6) NOT NULL,
    end_time DATETIME(6) NOT NULL,
    version INT NOT NULL DEFAULT 0,
    CONSTRAINT ck_voucher_stock CHECK (stock >= 0),
    CONSTRAINT ck_voucher_time CHECK (end_time > start_time)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS t_voucher_order (
    order_id BIGINT NOT NULL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    voucher_id BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'UNPAID',
    version INT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uk_user_voucher (user_id, voucher_id),
    KEY idx_order_status_created (status, created_at),
    CONSTRAINT fk_order_voucher FOREIGN KEY (voucher_id) REFERENCES t_voucher_seckill(id),
    CONSTRAINT fk_order_user FOREIGN KEY (user_id) REFERENCES t_tenant_account(id),
    CONSTRAINT ck_order_status CHECK (status IN ('UNPAID', 'PAID', 'CLOSED'))
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS t_voucher_batch_code (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    batch_no VARCHAR(64) NOT NULL,
    code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    shard_key INT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'NEW',
    UNIQUE KEY uk_voucher_code (code),
    KEY idx_batch_shard (batch_no, shard_key),
    CONSTRAINT ck_batch_code_status CHECK (status IN ('NEW', 'USED', 'VOID'))
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS t_token_billing_log (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    request_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    tenant_id BIGINT NOT NULL,
    model_name VARCHAR(128) NOT NULL,
    prompt_tokens BIGINT NOT NULL,
    completion_tokens BIGINT NOT NULL,
    consume_tokens BIGINT NOT NULL,
    cost_amount DECIMAL(18,6) NOT NULL,
    upstream_node VARCHAR(64) NOT NULL,
    fallback_triggered BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uk_billing_request (request_id),
    KEY idx_tenant_id_created (tenant_id, id DESC, consume_tokens, model_name, cost_amount),
    CONSTRAINT fk_billing_tenant FOREIGN KEY (tenant_id) REFERENCES t_tenant_account(id),
    CONSTRAINT ck_billing_tokens CHECK (
        prompt_tokens >= 0 AND completion_tokens >= 0
        AND consume_tokens = prompt_tokens + completion_tokens
    ),
    CONSTRAINT ck_billing_cost CHECK (cost_amount >= 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS t_outbox_event (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    event_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    payload TEXT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    published_at DATETIME(6) NULL,
    UNIQUE KEY uk_outbox_event (event_key),
    KEY idx_outbox_pending (published_at, id)
) ENGINE=InnoDB;

INSERT INTO t_tenant_account (id, api_key_hash, token_balance, qps_limit)
VALUES (1, SHA2('ag-demo-key', 256), 1000000, 100);

INSERT INTO t_voucher_seckill (id, title, stock, start_time, end_time)
VALUES (1, 'AegisGate demo compute voucher', 100, '2025-01-01', '2035-01-01');
