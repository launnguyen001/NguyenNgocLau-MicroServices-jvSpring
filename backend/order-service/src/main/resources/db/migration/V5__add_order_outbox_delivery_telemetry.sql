ALTER TABLE order_outbox
  ADD COLUMN attempts INT NOT NULL DEFAULT 0,
  ADD COLUMN last_error TEXT NULL;

ALTER TABLE order_outbox
  ADD CONSTRAINT ck_order_outbox_attempts CHECK (attempts >= 0);
