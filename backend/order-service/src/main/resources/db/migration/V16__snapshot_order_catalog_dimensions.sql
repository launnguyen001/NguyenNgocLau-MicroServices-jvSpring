ALTER TABLE order_items
  ADD COLUMN product_id BINARY(16) NULL AFTER listing_id,
  ADD COLUMN brand_id BINARY(16) NULL AFTER product_id,
  ADD COLUMN category_id BINARY(16) NULL AFTER brand_id,
  ADD INDEX idx_order_items_brand_order (brand_id, order_id),
  ADD INDEX idx_order_items_category_order (category_id, order_id);
