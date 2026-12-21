ALTER TABLE shipments ADD COLUMN customer_id UUID;
CREATE INDEX ix_shipments_customer_id ON shipments(customer_id);
