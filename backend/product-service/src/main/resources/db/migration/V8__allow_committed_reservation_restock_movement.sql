ALTER TABLE inventory_movements
    DROP CONSTRAINT ck_inventory_movements_type;

ALTER TABLE inventory_movements
    ADD CONSTRAINT ck_inventory_movements_type
    CHECK (movement_type IN ('RECEIPT', 'ADJUSTMENT', 'RESERVE', 'RELEASE', 'COMMIT', 'RESTOCK', 'RETURN'));
