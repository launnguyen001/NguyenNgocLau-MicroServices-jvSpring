CREATE TABLE order_status_history (
  id BINARY(16) NOT NULL PRIMARY KEY,
  order_id BINARY(16) NOT NULL,
  from_status VARCHAR(24) NULL,
  to_status VARCHAR(24) NOT NULL,
  actor_type VARCHAR(32) NOT NULL,
  event_type VARCHAR(80) NOT NULL,
  note TEXT NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  CONSTRAINT fk_order_status_history_order FOREIGN KEY (order_id) REFERENCES customer_orders(id),
  INDEX idx_order_status_history_order_created (order_id, created_at)
);
