CREATE TABLE cart_items (
  id BINARY(16) NOT NULL PRIMARY KEY,
  customer_id BINARY(16) NOT NULL,
  sku_id BINARY(16) NOT NULL,
  quantity BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  CONSTRAINT ck_cart_items_quantity CHECK (quantity > 0 AND quantity <= 99),
  UNIQUE KEY uq_cart_items_customer_sku (customer_id, sku_id),
  INDEX ix_cart_items_customer_created (customer_id, created_at)
);
