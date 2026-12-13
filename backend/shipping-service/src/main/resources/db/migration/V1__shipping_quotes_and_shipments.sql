CREATE TABLE shipping_quotes (
  id UUID PRIMARY KEY,
  provider VARCHAR(12) NOT NULL,
  amount BIGINT NOT NULL CHECK (amount >= 0),
  currency CHAR(3) NOT NULL,
  delivery_available BOOLEAN NOT NULL,
  provider_quote_name VARCHAR(120),
  request_snapshot TEXT NOT NULL,
  response_snapshot TEXT NOT NULL,
  expires_at TIMESTAMPTZ NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE shipments (
  id UUID PRIMARY KEY,
  order_id UUID NOT NULL,
  seller_id UUID NOT NULL,
  shipment_status VARCHAR(24) NOT NULL,
  address_snapshot TEXT NOT NULL,
  items_snapshot TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT uq_shipments_order_seller UNIQUE(order_id, seller_id)
);
CREATE INDEX ix_shipments_order ON shipments(order_id);
CREATE TABLE shipment_tracking_events (
  id UUID PRIMARY KEY,
  shipment_id UUID NOT NULL REFERENCES shipments(id),
  provider VARCHAR(12) NOT NULL,
  provider_status VARCHAR(80) NOT NULL,
  shipment_status VARCHAR(24) NOT NULL,
  occurred_at TIMESTAMPTZ NOT NULL,
  payload TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_shipment_tracking_events_history ON shipment_tracking_events(shipment_id, occurred_at);
CREATE TABLE shipping_outbox (
  id BIGSERIAL PRIMARY KEY,
  aggregate_id UUID NOT NULL,
  event_key VARCHAR(160) NOT NULL,
  payload TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  published_at TIMESTAMPTZ
);
CREATE INDEX ix_shipping_outbox_pending ON shipping_outbox(published_at, id);
