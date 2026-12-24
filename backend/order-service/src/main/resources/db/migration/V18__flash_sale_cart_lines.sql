-- Allow normal and Flash Sale lines for the same SKU to coexist in a customer cart.
ALTER TABLE cart_items
  DROP INDEX uq_cart_items_customer_sku,
  ADD COLUMN flash_sale_line_id BINARY(16) NOT NULL DEFAULT X'00000000000000000000000000000000' AFTER sku_id,
  ADD UNIQUE KEY uq_cart_items_customer_sku_flash_line (customer_id, sku_id, flash_sale_line_id);
