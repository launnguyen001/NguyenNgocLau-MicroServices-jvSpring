CREATE TABLE user_outbox_events (
  id UUID PRIMARY KEY,
  event_type VARCHAR(160) NOT NULL,
  aggregate_type VARCHAR(60) NOT NULL,
  aggregate_id UUID NOT NULL,
  payload JSONB NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  published_at TIMESTAMPTZ,
  attempts INTEGER NOT NULL DEFAULT 0,
  last_error TEXT,
  CONSTRAINT ck_user_outbox_attempts CHECK (attempts >= 0)
);

CREATE INDEX ix_user_outbox_unpublished
  ON user_outbox_events (created_at, id)
  WHERE published_at IS NULL;
