ALTER TABLE shipments
  ADD COLUMN carrier_provider VARCHAR(12) NOT NULL DEFAULT 'GHN',
  ADD COLUMN shipping_quote_id UUID,
  ADD COLUMN shipping_fee BIGINT NOT NULL DEFAULT 0 CHECK (shipping_fee >= 0);
