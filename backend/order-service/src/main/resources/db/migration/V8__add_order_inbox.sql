CREATE TABLE order_inbox (
  event_id BINARY(16) NOT NULL PRIMARY KEY,
  event_type VARCHAR(96) NOT NULL,
  producer VARCHAR(64) NOT NULL,
  aggregate_id BINARY(16),
  payload LONGTEXT NOT NULL,
  status VARCHAR(16) NOT NULL,
  received_at DATETIME(6) NOT NULL,
  processed_at DATETIME(6),
  INDEX ix_order_inbox_status_received (status, received_at)
);
