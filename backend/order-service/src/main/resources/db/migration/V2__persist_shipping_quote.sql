ALTER TABLE customer_orders
  ADD COLUMN shipping_fee BIGINT NOT NULL DEFAULT 0,
  ADD COLUMN shipping_provider VARCHAR(12) NOT NULL DEFAULT 'GHN',
  ADD COLUMN shipping_quote_id BINARY(16) NULL;

-- Legacy rows predate checkout carrier quotes. New orders always store a quote identifier.
