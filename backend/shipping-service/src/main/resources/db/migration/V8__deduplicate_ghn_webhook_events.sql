ALTER TABLE shipment_tracking_events ADD COLUMN provider_event_key VARCHAR(255);
-- PostgreSQL unique indexes allow multiple NULLs; a full index is required for
-- ON CONFLICT(provider_event_key) inference while legacy rows remain NULL.
CREATE UNIQUE INDEX uq_shipment_tracking_provider_event
  ON shipment_tracking_events(provider_event_key);
