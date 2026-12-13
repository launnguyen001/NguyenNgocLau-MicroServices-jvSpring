ALTER TABLE products
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;

CREATE INDEX ix_products_active_approval
    ON products (is_active, approval_status);
