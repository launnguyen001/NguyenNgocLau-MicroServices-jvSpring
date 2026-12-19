CREATE TABLE cant_deliver_reasoning (
  id BINARY(16) NOT NULL PRIMARY KEY,
  order_id BINARY(16) NOT NULL,
  source_service VARCHAR(32) NOT NULL,
  responsible_party VARCHAR(32) NOT NULL,
  reason_code VARCHAR(80) NOT NULL,
  reason_description TEXT NOT NULL,
  resolution_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  resolution_action VARCHAR(32),
  created_at DATETIME(6) NOT NULL,
  resolved_at DATETIME(6),
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT fk_cant_deliver_reason_order FOREIGN KEY (order_id) REFERENCES customer_orders(id),
  INDEX ix_cant_deliver_reason_order_history (order_id, created_at),
  INDEX ix_cant_deliver_reason_resolution (resolution_status, updated_at)
);
