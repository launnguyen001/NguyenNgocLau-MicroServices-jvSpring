CREATE TABLE customer_orders (
  id BINARY(16) NOT NULL PRIMARY KEY,
  customer_id BINARY(16) NOT NULL,
  status VARCHAR(24) NOT NULL,
  subtotal DECIMAL(19,4) NOT NULL,
  currency CHAR(3) NOT NULL,
  idempotency_key VARCHAR(160) NOT NULL,
  address_id BINARY(16) NOT NULL,
  recipient_name VARCHAR(160) NOT NULL,
  recipient_phone VARCHAR(32) NOT NULL,
  country_code CHAR(2) NOT NULL,
  postal_code VARCHAR(24),
  region VARCHAR(120),
  city VARCHAR(120) NOT NULL,
  district VARCHAR(120),
  ward VARCHAR(120),
  address_line1 VARCHAR(240) NOT NULL,
  address_line2 VARCHAR(240),
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  INDEX ix_customer_orders_customer_created (customer_id, created_at),
  UNIQUE KEY uq_customer_order_idempotency (customer_id, idempotency_key)
);

CREATE TABLE order_items (
  id BINARY(16) NOT NULL PRIMARY KEY,
  order_id BINARY(16) NOT NULL,
  sku_id BINARY(16) NOT NULL,
  listing_id BINARY(16) NOT NULL,
  seller_id BINARY(16) NOT NULL,
  inventory_id BINARY(16) NOT NULL,
  reservation_id BINARY(16) NOT NULL,
  quantity BIGINT NOT NULL,
  unit_price DECIMAL(19,4) NOT NULL,
  currency CHAR(3) NOT NULL,
  sku_label VARCHAR(100) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES customer_orders(id),
  INDEX ix_order_items_order (order_id),
  INDEX ix_order_items_seller (seller_id)
);

CREATE TABLE order_outbox (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  aggregate_id BINARY(16) NOT NULL,
  event_type VARCHAR(64) NOT NULL,
  event_key VARCHAR(160) NOT NULL,
  payload LONGTEXT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  published_at DATETIME(6),
  INDEX ix_order_outbox_pending (published_at, id)
);
