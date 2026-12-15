ALTER TABLE brands DROP CONSTRAINT ck_brands_approval_status;
ALTER TABLE brands ADD CONSTRAINT ck_brands_approval_status
    CHECK (approval_status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED', 'SUSPENDED'));

ALTER TABLE categories DROP CONSTRAINT ck_categories_approval_status;
ALTER TABLE categories ADD CONSTRAINT ck_categories_approval_status
    CHECK (approval_status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED', 'SUSPENDED'));

ALTER TABLE products DROP CONSTRAINT ck_products_approval_status;
ALTER TABLE products ADD CONSTRAINT ck_products_approval_status
    CHECK (approval_status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED', 'SUSPENDED'));

ALTER TABLE product_listings DROP CONSTRAINT ck_product_listings_status;
ALTER TABLE product_listings ADD CONSTRAINT ck_product_listings_status
    CHECK (listing_status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED', 'PAUSED', 'SUSPENDED', 'ARCHIVED'));
