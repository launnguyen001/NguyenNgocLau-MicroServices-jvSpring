-- Flash Sale module: campaign, line, per-line allocation ledger, and meaning-B inventory invariant.
-- Meaning B: physical stock = on_hand_quantity + allocated_quantity + reserved_quantity.
-- on_hand_quantity = normal sellable pool, excluding earmarked and reserved units.

CREATE TABLE flash_sales (
    id UUID PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    registration_start_at TIMESTAMPTZ NOT NULL,
    registration_end_at TIMESTAMPTZ NOT NULL,
    sale_start_at TIMESTAMPTZ NOT NULL,
    sale_end_at TIMESTAMPTZ NOT NULL,
    closed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_flash_sales_status CHECK (status IN ('DRAFT', 'OPEN', 'ACTIVE', 'CLOSED')),
    CONSTRAINT ck_flash_sales_registration_window CHECK (registration_end_at >= registration_start_at),
    CONSTRAINT ck_flash_sales_sale_window CHECK (sale_end_at >= sale_start_at)
);

CREATE INDEX ix_flash_sales_status_sale_end ON flash_sales (status, sale_end_at);

CREATE TABLE flash_sale_lines (
    id UUID PRIMARY KEY,
    flash_sale_id UUID NOT NULL REFERENCES flash_sales (id) ON DELETE RESTRICT,
    seller_id UUID NOT NULL,
    sku_id UUID NOT NULL REFERENCES skus (id) ON DELETE RESTRICT,
    registered_quantity BIGINT NOT NULL,
    sale_price NUMERIC(19, 4) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'VND',
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    approved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_flash_sale_lines_campaign_seller_sku UNIQUE (flash_sale_id, seller_id, sku_id),
    CONSTRAINT ck_flash_sale_lines_quantity CHECK (registered_quantity > 0),
    CONSTRAINT ck_flash_sale_lines_price CHECK (sale_price > 0),
    CONSTRAINT ck_flash_sale_lines_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CLOSED'))
);

CREATE INDEX ix_flash_sale_lines_seller ON flash_sale_lines (seller_id, status);
CREATE INDEX ix_flash_sale_lines_sku ON flash_sale_lines (sku_id, status);
CREATE INDEX ix_flash_sale_lines_campaign_status ON flash_sale_lines (flash_sale_id, status);

-- One allocation ledger per approved line; multiple campaigns may earmark the same SKU.
CREATE TABLE flash_sale_allocations (
    id UUID PRIMARY KEY,
    line_id UUID NOT NULL UNIQUE REFERENCES flash_sale_lines (id) ON DELETE RESTRICT,
    inventory_id UUID NOT NULL REFERENCES inventories (id) ON DELETE RESTRICT,
    allocated_quantity BIGINT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_flash_sale_allocations_quantity CHECK (allocated_quantity >= 0),
    CONSTRAINT ck_flash_sale_allocations_version CHECK (version >= 0)
);

CREATE INDEX ix_flash_sale_allocations_inventory ON flash_sale_allocations (inventory_id);

-- Meaning B migration of the existing inventory aggregate.
-- Drop the old CHECK before reducing on_hand by reserved: previously reserved was a subset of on_hand;
-- now reserved is a disjoint pool, so reserved may legitimately exceed on_hand.
ALTER TABLE inventories ADD COLUMN allocated_quantity BIGINT NOT NULL DEFAULT 0;
ALTER TABLE inventories DROP CONSTRAINT ck_inventories_reserved_not_over_on_hand;
ALTER TABLE inventories
    ADD CONSTRAINT ck_inventories_allocated_non_negative CHECK (allocated_quantity >= 0);

UPDATE inventories
   SET on_hand_quantity = on_hand_quantity - reserved_quantity,
       version = version + 1;

-- Local correlation on reservations: Product resolves the release/restock destination pool
-- without reading the Order database.
ALTER TABLE inventory_reservations
    ADD COLUMN source_order VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
    ADD COLUMN flash_sale_line_id UUID NULL REFERENCES flash_sale_lines (id) ON DELETE RESTRICT;

ALTER TABLE inventory_reservations
    ADD CONSTRAINT ck_inventory_reservations_source CHECK (source_order IN ('NORMAL', 'FLASH_SALE'));

CREATE INDEX ix_inventory_reservations_source_line
    ON inventory_reservations (source_order, flash_sale_line_id);

-- Movement ledger: track allocated pool deltas and Flash Sale correlation.
ALTER TABLE inventory_movements
    ADD COLUMN allocated_delta BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN flash_sale_line_id UUID NULL,
    ADD COLUMN campaign_id UUID NULL;

ALTER TABLE inventory_movements DROP CONSTRAINT ck_inventory_movements_type;
ALTER TABLE inventory_movements
    ADD CONSTRAINT ck_inventory_movements_type
    CHECK (movement_type IN (
        'RECEIPT', 'ADJUSTMENT', 'RESERVE', 'RELEASE', 'COMMIT', 'RESTOCK', 'RETURN',
        'ALLOCATE', 'CAMPAIGN_CLOSE'
    ));

-- A Flash Sale restock into an active allocation only changes allocated_delta.
ALTER TABLE inventory_movements DROP CONSTRAINT ck_inventory_movements_non_zero_delta;
ALTER TABLE inventory_movements
    ADD CONSTRAINT ck_inventory_movements_non_zero_delta
    CHECK (on_hand_delta <> 0 OR allocated_delta <> 0 OR reserved_delta <> 0);

CREATE INDEX ix_inventory_movements_campaign ON inventory_movements (campaign_id, created_at DESC);
CREATE INDEX ix_inventory_movements_line ON inventory_movements (flash_sale_line_id, created_at DESC);

-- Command inbox: deduplicates Kafka command delivery atomically with the reservation transaction.
CREATE TABLE product_command_inbox (
    command_id UUID PRIMARY KEY,
    topic VARCHAR(120) NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
