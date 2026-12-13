-- Product Service relational schema.
-- PostgreSQL is the source of truth for catalog, seller listings, SKU prices and inventory.
-- Flexible SKU specifications remain in MongoDB and reference skus.id without a cross-database FK.

CREATE TABLE brands (
    id UUID PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    slug VARCHAR(180) NOT NULL,
    description TEXT,
    approval_status VARCHAR(24) NOT NULL DEFAULT 'PENDING_REVIEW',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    submitted_at TIMESTAMPTZ,
    reviewed_at TIMESTAMPTZ,
    reviewed_by_user_id UUID,
    rejection_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_brands_approval_status
        CHECK (approval_status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED'))
);

CREATE UNIQUE INDEX ux_brands_slug_ci ON brands (lower(slug));
CREATE INDEX ix_brands_approval_status ON brands (approval_status);

CREATE TABLE categories (
    id UUID PRIMARY KEY,
    parent_category_id UUID REFERENCES categories (id) ON DELETE RESTRICT,
    name VARCHAR(160) NOT NULL,
    slug VARCHAR(180) NOT NULL,
    description TEXT,
    approval_status VARCHAR(24) NOT NULL DEFAULT 'PENDING_REVIEW',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    display_order INTEGER NOT NULL DEFAULT 0,
    submitted_at TIMESTAMPTZ,
    reviewed_at TIMESTAMPTZ,
    reviewed_by_user_id UUID,
    rejection_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_categories_not_own_parent CHECK (parent_category_id IS NULL OR parent_category_id <> id),
    CONSTRAINT ck_categories_display_order CHECK (display_order >= 0),
    CONSTRAINT ck_categories_approval_status
        CHECK (approval_status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED'))
);

CREATE UNIQUE INDEX ux_categories_slug_ci ON categories (lower(slug));
CREATE INDEX ix_categories_parent_category_id ON categories (parent_category_id);
CREATE INDEX ix_categories_approval_status ON categories (approval_status);

CREATE TABLE products (
    id UUID PRIMARY KEY,
    brand_id UUID NOT NULL REFERENCES brands (id) ON DELETE RESTRICT,
    category_id UUID NOT NULL REFERENCES categories (id) ON DELETE RESTRICT,
    name VARCHAR(240) NOT NULL,
    slug VARCHAR(260) NOT NULL,
    description TEXT,
    approval_status VARCHAR(24) NOT NULL DEFAULT 'PENDING_REVIEW',
    submitted_at TIMESTAMPTZ,
    reviewed_at TIMESTAMPTZ,
    reviewed_by_user_id UUID,
    rejection_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_products_approval_status
        CHECK (approval_status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED'))
);

CREATE UNIQUE INDEX ux_products_slug_ci ON products (lower(slug));
CREATE INDEX ix_products_brand_id ON products (brand_id);
CREATE INDEX ix_products_category_id ON products (category_id);
CREATE INDEX ix_products_approval_status ON products (approval_status);

CREATE TABLE product_listings (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    seller_id UUID NOT NULL,
    title VARCHAR(240),
    description TEXT,
    listing_status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
    submitted_at TIMESTAMPTZ,
    reviewed_at TIMESTAMPTZ,
    reviewed_by_user_id UUID,
    rejection_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_product_listings_product_seller UNIQUE (product_id, seller_id),
    CONSTRAINT ck_product_listings_status
        CHECK (listing_status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED', 'PAUSED', 'ARCHIVED'))
);

CREATE INDEX ix_product_listings_product_id ON product_listings (product_id);
CREATE INDEX ix_product_listings_seller_id ON product_listings (seller_id);
CREATE INDEX ix_product_listings_status ON product_listings (listing_status);
CREATE INDEX ix_product_listings_seller_status ON product_listings (seller_id, listing_status);

CREATE TABLE listing_media (
    id UUID PRIMARY KEY,
    listing_id UUID NOT NULL REFERENCES product_listings (id) ON DELETE CASCADE,
    media_type VARCHAR(12) NOT NULL,
    media_url TEXT NOT NULL,
    thumbnail_url TEXT,
    alt_text VARCHAR(500),
    display_order INTEGER NOT NULL DEFAULT 0,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_listing_media_type CHECK (media_type IN ('IMAGE', 'VIDEO')),
    CONSTRAINT ck_listing_media_display_order CHECK (display_order >= 0),
    CONSTRAINT ck_listing_media_url_not_blank CHECK (length(btrim(media_url)) > 0)
);

CREATE INDEX ix_listing_media_listing_order ON listing_media (listing_id, display_order, created_at);
CREATE UNIQUE INDEX ux_listing_media_one_primary_per_listing
    ON listing_media (listing_id)
    WHERE is_primary = TRUE;

CREATE TABLE listing_highlights (
    id UUID PRIMARY KEY,
    listing_id UUID NOT NULL REFERENCES product_listings (id) ON DELETE CASCADE,
    content VARCHAR(300) NOT NULL,
    display_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_listing_highlights_content_not_blank CHECK (length(btrim(content)) > 0),
    CONSTRAINT ck_listing_highlights_display_order CHECK (display_order >= 0),
    CONSTRAINT uq_listing_highlights_order UNIQUE (listing_id, display_order)
);

CREATE INDEX ix_listing_highlights_listing_id ON listing_highlights (listing_id);

CREATE TABLE skus (
    id UUID PRIMARY KEY,
    listing_id UUID NOT NULL REFERENCES product_listings (id) ON DELETE RESTRICT,
    seller_sku VARCHAR(100) NOT NULL,
    price NUMERIC(19, 4) NOT NULL,
    currency CHAR(3) NOT NULL,
    sku_status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_skus_listing_seller_sku UNIQUE (listing_id, seller_sku),
    CONSTRAINT ck_skus_price_non_negative CHECK (price >= 0),
    CONSTRAINT ck_skus_currency CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_skus_status CHECK (sku_status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX ix_skus_listing_id ON skus (listing_id);
CREATE INDEX ix_skus_status ON skus (sku_status);

-- One inventory aggregate per SKU. available quantity = on_hand_quantity - reserved_quantity.
CREATE TABLE inventories (
    id UUID PRIMARY KEY,
    sku_id UUID NOT NULL UNIQUE REFERENCES skus (id) ON DELETE RESTRICT,
    on_hand_quantity BIGINT NOT NULL DEFAULT 0,
    reserved_quantity BIGINT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_inventories_on_hand_non_negative CHECK (on_hand_quantity >= 0),
    CONSTRAINT ck_inventories_reserved_non_negative CHECK (reserved_quantity >= 0),
    CONSTRAINT ck_inventories_reserved_not_over_on_hand CHECK (reserved_quantity <= on_hand_quantity),
    CONSTRAINT ck_inventories_version_non_negative CHECK (version >= 0)
);

CREATE TABLE inventory_reservations (
    id UUID PRIMARY KEY,
    inventory_id UUID NOT NULL REFERENCES inventories (id) ON DELETE RESTRICT,
    order_id UUID NOT NULL,
    quantity BIGINT NOT NULL,
    idempotency_key VARCHAR(160) NOT NULL,
    reservation_status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    expires_at TIMESTAMPTZ NOT NULL,
    committed_at TIMESTAMPTZ,
    released_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_inventory_reservations_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT ck_inventory_reservations_quantity CHECK (quantity > 0),
    CONSTRAINT ck_inventory_reservations_status
        CHECK (reservation_status IN ('ACTIVE', 'COMMITTED', 'RELEASED', 'EXPIRED'))
);

CREATE INDEX ix_inventory_reservations_inventory_status
    ON inventory_reservations (inventory_id, reservation_status);
CREATE INDEX ix_inventory_reservations_order_id ON inventory_reservations (order_id);
CREATE INDEX ix_inventory_reservations_expiry
    ON inventory_reservations (expires_at)
    WHERE reservation_status = 'ACTIVE';

CREATE TABLE inventory_movements (
    id UUID PRIMARY KEY,
    inventory_id UUID NOT NULL REFERENCES inventories (id) ON DELETE RESTRICT,
    reservation_id UUID REFERENCES inventory_reservations (id) ON DELETE RESTRICT,
    movement_type VARCHAR(20) NOT NULL,
    on_hand_delta BIGINT NOT NULL DEFAULT 0,
    reserved_delta BIGINT NOT NULL DEFAULT 0,
    reference_type VARCHAR(40),
    reference_id UUID,
    reason VARCHAR(500),
    idempotency_key VARCHAR(160),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_inventory_movements_type
        CHECK (movement_type IN ('RECEIPT', 'ADJUSTMENT', 'RESERVE', 'RELEASE', 'COMMIT', 'RETURN')),
    CONSTRAINT ck_inventory_movements_non_zero_delta
        CHECK (on_hand_delta <> 0 OR reserved_delta <> 0)
);

CREATE INDEX ix_inventory_movements_inventory_created
    ON inventory_movements (inventory_id, created_at DESC);
CREATE INDEX ix_inventory_movements_reservation_id ON inventory_movements (reservation_id);
CREATE UNIQUE INDEX ux_inventory_movements_idempotency_key
    ON inventory_movements (idempotency_key)
    WHERE idempotency_key IS NOT NULL;

-- Inventory movement history is append-only; corrections must be compensating movements.
CREATE FUNCTION prevent_inventory_movement_mutation()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'inventory_movements is append-only; create a compensating movement instead';
END;
$$;

CREATE TRIGGER trg_inventory_movements_no_update_delete
    BEFORE UPDATE OR DELETE ON inventory_movements
    FOR EACH ROW EXECUTE FUNCTION prevent_inventory_movement_mutation();

CREATE TABLE reviews (
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
    listing_id UUID REFERENCES product_listings (id) ON DELETE RESTRICT,
    customer_id UUID NOT NULL,
    order_id UUID NOT NULL,
    rating SMALLINT NOT NULL,
    title VARCHAR(200),
    body TEXT,
    review_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    moderated_by_user_id UUID,
    moderated_at TIMESTAMPTZ,
    moderation_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_reviews_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT ck_reviews_status CHECK (review_status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE INDEX ix_reviews_product_status_created
    ON reviews (product_id, review_status, created_at DESC);
CREATE INDEX ix_reviews_listing_id ON reviews (listing_id);
CREATE INDEX ix_reviews_customer_id ON reviews (customer_id);
CREATE INDEX ix_reviews_order_id ON reviews (order_id);

CREATE TABLE review_images (
    id UUID PRIMARY KEY,
    review_id UUID NOT NULL REFERENCES reviews (id) ON DELETE CASCADE,
    image_url TEXT NOT NULL,
    alt_text VARCHAR(500),
    display_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_review_images_display_order CHECK (display_order >= 0),
    CONSTRAINT ck_review_images_url_not_blank CHECK (length(btrim(image_url)) > 0),
    CONSTRAINT uq_review_images_order UNIQUE (review_id, display_order)
);

CREATE INDEX ix_review_images_review_id ON review_images (review_id);
