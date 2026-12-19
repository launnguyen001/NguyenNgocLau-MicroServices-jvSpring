ALTER TABLE shipments
  ADD COLUMN carrier_order_code VARCHAR(64),
  ADD COLUMN create_failure_code VARCHAR(80),
  ADD COLUMN create_failure_description TEXT;

CREATE UNIQUE INDEX uq_shipments_carrier_order_code
  ON shipments(carrier_order_code)
  WHERE carrier_order_code IS NOT NULL;

CREATE INDEX ix_shipments_creation_retry
  ON shipments(shipment_status, created_at);
