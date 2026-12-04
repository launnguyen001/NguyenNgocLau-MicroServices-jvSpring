CREATE TABLE inventory_reservations (
    id UUID PRIMARY KEY,
    listing_id UUID NOT NULL,
    order_id UUID NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    idempotency_key VARCHAR(128) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_inventory_reservations_idempotency UNIQUE (idempotency_key),
    CONSTRAINT fk_inventory_reservations_listing FOREIGN KEY (listing_id)
        REFERENCES product_listings (id) ON DELETE RESTRICT
);

CREATE INDEX ix_inventory_reservations_listing_id ON inventory_reservations (listing_id);
CREATE INDEX ix_inventory_reservations_expiry ON inventory_reservations (status, expires_at);

CREATE TABLE inventory_movements (
    id UUID PRIMARY KEY,
    inventory_id UUID NOT NULL,
    movement_type VARCHAR(32) NOT NULL,
    available_delta INTEGER NOT NULL,
    reserved_delta INTEGER NOT NULL,
    reference_id UUID,
    reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_inventory_movements_inventory FOREIGN KEY (inventory_id)
        REFERENCES inventories (id) ON DELETE RESTRICT
);

CREATE INDEX ix_inventory_movements_inventory_created ON inventory_movements (inventory_id, created_at DESC);
