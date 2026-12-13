ALTER TABLE products
    ADD COLUMN submitted_by_seller_id UUID;

CREATE INDEX ix_products_submitted_by_seller_id
    ON products (submitted_by_seller_id);
