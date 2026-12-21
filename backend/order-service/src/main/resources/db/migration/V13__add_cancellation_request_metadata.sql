ALTER TABLE customer_orders
  ADD COLUMN cancel_requested_status VARCHAR(24) NULL,
  ADD COLUMN cancel_requested_actor VARCHAR(32) NULL,
  ADD COLUMN cancel_reason_code VARCHAR(80) NULL,
  ADD COLUMN cancel_reason_description TEXT NULL;
