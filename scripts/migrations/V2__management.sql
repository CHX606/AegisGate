ALTER TABLE t_tenant_account
  ADD COLUMN name VARCHAR(128) NOT NULL DEFAULT 'Tenant',
  ADD COLUMN enabled BOOLEAN NOT NULL DEFAULT TRUE;
UPDATE t_tenant_account SET name = 'Demo workspace', enabled = ${demoEnabled} WHERE id = 1;

CREATE TABLE t_gateway_channel (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(64) NOT NULL UNIQUE,
  base_url VARCHAR(255) NOT NULL,
  api_key_ciphertext TEXT NULL,
  weight INT NOT NULL DEFAULT 1,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  CONSTRAINT ck_channel_weight CHECK (weight BETWEEN 1 AND 100)
) ENGINE=InnoDB;

CREATE TABLE t_model_alias (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  alias VARCHAR(128) NOT NULL UNIQUE,
  display_name VARCHAR(128) NOT NULL,
  input_price DECIMAL(18,6) NOT NULL,
  output_price DECIMAL(18,6) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  CONSTRAINT ck_model_price CHECK (input_price >= 0 AND output_price >= 0)
) ENGINE=InnoDB;

CREATE TABLE t_model_route (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  model_id BIGINT NOT NULL,
  channel_id BIGINT NOT NULL,
  upstream_model VARCHAR(128) NOT NULL,
  UNIQUE KEY uk_model_channel (model_id, channel_id),
  FOREIGN KEY (model_id) REFERENCES t_model_alias(id) ON DELETE CASCADE,
  FOREIGN KEY (channel_id) REFERENCES t_gateway_channel(id)
) ENGINE=InnoDB;

ALTER TABLE t_token_billing_log
  ADD COLUMN upstream_model VARCHAR(128) NOT NULL DEFAULT '',
  ADD COLUMN input_price DECIMAL(18,6) NOT NULL DEFAULT 1,
  ADD COLUMN output_price DECIMAL(18,6) NOT NULL DEFAULT 1,
  ADD COLUMN currency CHAR(3) NOT NULL DEFAULT 'USD',
  ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'SUCCESS',
  ADD COLUMN http_status INT NOT NULL DEFAULT 200,
  ADD COLUMN latency_ms BIGINT NOT NULL DEFAULT 0,
  ADD COLUMN ttft_ms BIGINT NOT NULL DEFAULT 0,
  ADD COLUMN error_code VARCHAR(64) NOT NULL DEFAULT '',
  ADD INDEX idx_billing_created (created_at, id),
  ADD INDEX idx_billing_model_created (model_name, created_at);

INSERT INTO t_gateway_channel (name,base_url,weight,enabled) VALUES
  ('OpenAI-Primary','http://mock-primary:8090',5,${demoEnabled}),
  ('Azure-Backup','http://mock-backup:8090',3,${demoEnabled}),
  ('Anthropic-Fallback','http://mock-fallback:8090',1,${demoEnabled});
INSERT INTO t_model_alias (alias,display_name,input_price,output_price,enabled)
VALUES ('demo-model','Demo model',1,2,${demoEnabled});
INSERT INTO t_model_route (model_id,channel_id,upstream_model)
SELECT m.id,c.id,'demo-model' FROM t_model_alias m CROSS JOIN t_gateway_channel c
WHERE m.alias = 'demo-model';
