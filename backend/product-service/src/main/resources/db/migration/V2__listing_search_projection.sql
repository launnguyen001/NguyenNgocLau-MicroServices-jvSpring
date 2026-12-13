ALTER TABLE product_listings
    ADD COLUMN seller_display_name VARCHAR(200),
    ADD COLUMN seller_slug VARCHAR(180);

CREATE INDEX ix_product_listings_search_status
    ON product_listings (listing_status, updated_at DESC);
