ALTER TABLE shipping_quotes
    ADD COLUMN customer_id UUID;

CREATE INDEX ix_shipping_quotes_customer_id ON shipping_quotes (customer_id);
