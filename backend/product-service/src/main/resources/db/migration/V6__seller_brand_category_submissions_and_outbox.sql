ALTER TABLE brands
  ADD COLUMN submitted_by_seller_id UUID;

ALTER TABLE categories
  ADD COLUMN submitted_by_seller_id UUID;

CREATE INDEX ix_brands_submitted_by_seller
  ON brands (submitted_by_seller_id, created_at DESC)
  WHERE submitted_by_seller_id IS NOT NULL;

CREATE INDEX ix_categories_submitted_by_seller
  ON categories (submitted_by_seller_id, created_at DESC)
  WHERE submitted_by_seller_id IS NOT NULL;

CREATE TABLE product_outbox_events (
  id UUID PRIMARY KEY,
  event_type VARCHAR(160) NOT NULL,
  aggregate_type VARCHAR(60) NOT NULL,
  aggregate_id UUID NOT NULL,
  payload JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  published_at TIMESTAMPTZ,
  attempts INTEGER NOT NULL DEFAULT 0,
  last_error TEXT,
  CONSTRAINT ck_product_outbox_attempts CHECK (attempts >= 0)
);

CREATE INDEX ix_product_outbox_unpublished
  ON product_outbox_events (created_at, id)
  WHERE published_at IS NULL;
