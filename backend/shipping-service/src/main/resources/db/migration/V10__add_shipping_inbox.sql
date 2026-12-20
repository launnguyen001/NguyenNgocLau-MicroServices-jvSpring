CREATE TABLE shipping_inbox (
  event_id UUID PRIMARY KEY,
  event_type VARCHAR(96) NOT NULL,
  producer VARCHAR(64) NOT NULL,
  aggregate_id UUID,
  payload TEXT NOT NULL,
  status VARCHAR(16) NOT NULL,
  received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  processed_at TIMESTAMPTZ,
  last_error TEXT
);

CREATE INDEX ix_shipping_inbox_status_received
  ON shipping_inbox (status, received_at);
