-- Reservation IDs are unknown until Product Service acknowledges each Saga command.
ALTER TABLE order_items
  MODIFY COLUMN reservation_id BINARY(16) NULL;

CREATE INDEX ix_customer_orders_master_created
  ON customer_orders(master_order_id, created_at);
