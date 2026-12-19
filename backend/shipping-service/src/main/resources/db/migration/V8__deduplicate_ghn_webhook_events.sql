ALTER TABLE shipment_tracking_events ADD COLUMN provider_event_key VARCHAR(255);
CREATE UNIQUE INDEX uq_shipment_tracking_provider_event
  ON shipment_tracking_events(provider_event_key)
  WHERE provider_event_key IS NOT NULL;
