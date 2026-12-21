ALTER TABLE shipping_outbox
  ADD COLUMN attempts INTEGER NOT NULL DEFAULT 0,
  ADD COLUMN last_error TEXT;

ALTER TABLE shipping_outbox
  ADD CONSTRAINT ck_shipping_outbox_attempts CHECK (attempts >= 0);
