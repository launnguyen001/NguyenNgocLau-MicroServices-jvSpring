-- Flash Sale source correlation carried through checkout, confirmation and cancellation sagas.
-- Backwards compatible: existing NORMAL rows default to source_order='NORMAL'.
ALTER TABLE customer_orders
  ADD COLUMN source_order VARCHAR(16) NOT NULL DEFAULT 'NORMAL' AFTER master_order_id,
  ADD CONSTRAINT ck_customer_orders_source_order CHECK (source_order IN ('NORMAL', 'FLASH_SALE')),
  ADD INDEX ix_customer_orders_source_order (source_order);

ALTER TABLE order_items
  ADD COLUMN flash_sale_campaign_id BINARY(16) NULL AFTER category_id,
  ADD COLUMN flash_sale_line_id BINARY(16) NULL AFTER flash_sale_campaign_id,
  ADD COLUMN flash_sale_sale_price DECIMAL(19,4) NULL AFTER flash_sale_line_id,
  ADD INDEX ix_order_items_flash_sale_line (flash_sale_line_id);

ALTER TABLE saga_steps
  ADD COLUMN source_order VARCHAR(16) NOT NULL DEFAULT 'NORMAL' AFTER sku_id,
  ADD COLUMN flash_sale_line_id BINARY(16) NULL AFTER source_order,
  ADD CONSTRAINT ck_saga_steps_source_order CHECK (source_order IN ('NORMAL', 'FLASH_SALE'));

ALTER TABLE order_cancellation_saga_steps
  ADD COLUMN source_order VARCHAR(16) NOT NULL DEFAULT 'NORMAL' AFTER sku_id,
  ADD COLUMN flash_sale_line_id BINARY(16) NULL AFTER source_order,
  ADD CONSTRAINT ck_order_cancellation_step_source_order CHECK (source_order IN ('NORMAL', 'FLASH_SALE'));
