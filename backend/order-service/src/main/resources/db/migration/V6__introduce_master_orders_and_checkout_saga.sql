-- A master order represents one customer checkout. Existing customer_orders rows
-- remain seller-scoped orders and are linked to the master aggregate in this migration.
CREATE TABLE master_orders (
  id BINARY(16) NOT NULL PRIMARY KEY,
  customer_id BINARY(16) NOT NULL,
  status VARCHAR(24) NOT NULL,
  subtotal DECIMAL(19,4) NOT NULL,
  currency CHAR(3) NOT NULL,
  idempotency_key VARCHAR(160) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_master_order_customer_idempotency UNIQUE (customer_id, idempotency_key),
  INDEX ix_master_orders_customer_created (customer_id, created_at)
);

ALTER TABLE customer_orders
  ADD COLUMN master_order_id BINARY(16) NULL,
  ADD INDEX ix_customer_orders_master_order (master_order_id),
  ADD CONSTRAINT fk_customer_orders_master_order
    FOREIGN KEY (master_order_id) REFERENCES master_orders(id);

CREATE TABLE saga_instances (
  id BINARY(16) NOT NULL PRIMARY KEY,
  master_order_id BINARY(16) NOT NULL,
  saga_type VARCHAR(48) NOT NULL DEFAULT 'CHECKOUT',
  status VARCHAR(32) NOT NULL,
  current_step VARCHAR(64),
  failure_code VARCHAR(80),
  failure_reason TEXT,
  started_at DATETIME(6) NOT NULL,
  completed_at DATETIME(6),
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uq_saga_instance_master_order UNIQUE (master_order_id),
  CONSTRAINT fk_saga_instance_master_order FOREIGN KEY (master_order_id) REFERENCES master_orders(id),
  INDEX ix_saga_instances_recovery (status, updated_at)
);

CREATE TABLE saga_steps (
  id BINARY(16) NOT NULL PRIMARY KEY,
  saga_id BINARY(16) NOT NULL,
  step_key VARCHAR(160) NOT NULL,
  step_type VARCHAR(40) NOT NULL,
  seller_order_id BINARY(16),
  sku_id BINARY(16) NOT NULL,
  quantity BIGINT NOT NULL,
  status VARCHAR(32) NOT NULL,
  reservation_id BINARY(16),
  command_id BINARY(16),
  retry_count INT NOT NULL DEFAULT 0,
  last_error TEXT,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_saga_step_key UNIQUE (saga_id, step_key),
  CONSTRAINT uq_saga_step_command UNIQUE (command_id),
  CONSTRAINT fk_saga_step_instance FOREIGN KEY (saga_id) REFERENCES saga_instances(id),
  CONSTRAINT fk_saga_step_seller_order FOREIGN KEY (seller_order_id) REFERENCES customer_orders(id),
  CONSTRAINT ck_saga_step_quantity CHECK (quantity > 0),
  CONSTRAINT ck_saga_step_retry_count CHECK (retry_count >= 0),
  INDEX ix_saga_steps_recovery (saga_id, status, created_at)
);

CREATE TABLE saga_compensation_logs (
  id BINARY(16) NOT NULL PRIMARY KEY,
  saga_id BINARY(16) NOT NULL,
  saga_step_id BINARY(16) NOT NULL,
  action VARCHAR(64) NOT NULL,
  status VARCHAR(32) NOT NULL,
  retry_count INT NOT NULL DEFAULT 0,
  error_message TEXT,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT fk_saga_compensation_instance FOREIGN KEY (saga_id) REFERENCES saga_instances(id),
  CONSTRAINT fk_saga_compensation_step FOREIGN KEY (saga_step_id) REFERENCES saga_steps(id),
  CONSTRAINT ck_saga_compensation_retry_count CHECK (retry_count >= 0),
  INDEX ix_saga_compensation_recovery (saga_id, status, updated_at)
);
