CREATE TABLE order_cancellation_sagas (
  id BINARY(16) NOT NULL PRIMARY KEY,
  order_id BINARY(16) NOT NULL,
  status VARCHAR(24) NOT NULL,
  retry_count INT NOT NULL DEFAULT 0,
  last_error TEXT,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_order_cancellation_saga_order UNIQUE (order_id),
  CONSTRAINT fk_order_cancellation_saga_order FOREIGN KEY (order_id) REFERENCES customer_orders(id),
  CONSTRAINT ck_order_cancellation_saga_retry CHECK (retry_count >= 0),
  INDEX ix_order_cancellation_saga_recovery (status, updated_at)
);

CREATE TABLE order_cancellation_saga_steps (
  id BINARY(16) NOT NULL PRIMARY KEY,
  cancellation_saga_id BINARY(16) NOT NULL,
  command_id BINARY(16) NOT NULL,
  reservation_id BINARY(16) NOT NULL,
  sku_id BINARY(16) NOT NULL,
  status VARCHAR(24) NOT NULL,
  retry_count INT NOT NULL DEFAULT 0,
  last_error TEXT,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT uq_order_cancellation_step_command UNIQUE (command_id),
  CONSTRAINT uq_order_cancellation_step_reservation UNIQUE (cancellation_saga_id, reservation_id),
  CONSTRAINT fk_order_cancellation_step_saga FOREIGN KEY (cancellation_saga_id)
    REFERENCES order_cancellation_sagas(id),
  CONSTRAINT ck_order_cancellation_step_retry CHECK (retry_count >= 0),
  INDEX ix_order_cancellation_step_status (cancellation_saga_id, status)
);
