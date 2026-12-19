ALTER TABLE customer_orders ADD COLUMN pickup_address_id BINARY(16);
CREATE INDEX ix_customer_orders_pickup_address ON customer_orders(pickup_address_id);
