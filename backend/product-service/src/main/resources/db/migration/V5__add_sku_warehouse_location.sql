-- A SKU has one inventory aggregate, so it can declare the seller warehouse it ships from.
-- The referenced seller address lives in User Service; there is intentionally no cross-service FK.
ALTER TABLE skus
  ADD COLUMN warehouse_address_id UUID NULL;

CREATE INDEX ix_skus_warehouse_address_id ON skus (warehouse_address_id);
