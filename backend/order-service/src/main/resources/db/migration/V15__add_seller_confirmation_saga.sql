CREATE TABLE seller_confirmation_sagas (
  id BINARY(16) NOT NULL PRIMARY KEY,
  order_id BINARY(16) NOT NULL,
  command_id BINARY(16) NOT NULL,
  status VARCHAR(32) NOT NULL,
  attempt_count INT NOT NULL DEFAULT 0,
  command_payload JSON NOT NULL,
  next_retry_at DATETIME(6) NOT NULL,
  last_error TEXT,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_seller_confirmation_order UNIQUE (order_id),
  CONSTRAINT uq_seller_confirmation_command UNIQUE (command_id),
  CONSTRAINT fk_seller_confirmation_order FOREIGN KEY (order_id) REFERENCES customer_orders(id),
  CONSTRAINT ck_seller_confirmation_attempt CHECK (attempt_count >= 0),
  INDEX ix_seller_confirmation_recovery (status, next_retry_at)
);
