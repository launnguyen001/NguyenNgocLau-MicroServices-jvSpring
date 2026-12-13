-- Idempotent local demo catalog: 50 approved products, each with one listing
-- and two active SKUs. Listing status alternates between PENDING_REVIEW and
-- APPROVED so both moderation states are represented without violating the
-- Product Service rule that only approved products can be listed.
BEGIN;

INSERT INTO brands (id, name, slug, description, approval_status, is_active, submitted_at, reviewed_at)
SELECT ('52000000-0000-4000-8000-' || lpad(seed.n::text, 12, '0'))::uuid,
       seed.name,
       seed.slug,
       seed.name || ' consumer electronics and accessories.',
       'APPROVED', TRUE, now() - interval '60 days', now() - interval '59 days'
FROM (VALUES
    (1, 'Anker', 'anker'),
    (2, 'Logitech', 'logitech'),
    (3, 'Samsung', 'samsung'),
    (4, 'Xiaomi', 'xiaomi'),
    (5, 'Sony', 'sony'),
    (6, 'JBL', 'jbl'),
    (7, 'Baseus', 'baseus'),
    (8, 'Acer', 'acer'),
    (9, 'Asus', 'asus'),
    (10, 'Belkin', 'belkin')
) AS seed(n, name, slug)
ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, slug = EXCLUDED.slug,
    description = EXCLUDED.description, approval_status = EXCLUDED.approval_status,
    is_active = EXCLUDED.is_active, submitted_at = EXCLUDED.submitted_at, reviewed_at = EXCLUDED.reviewed_at;

INSERT INTO categories (id, name, slug, description, approval_status, is_active, display_order, submitted_at, reviewed_at)
SELECT ('53000000-0000-4000-8000-' || lpad(seed.n::text, 12, '0'))::uuid,
       seed.name, seed.slug, seed.name || ' products.',
       'APPROVED', TRUE, seed.n, now() - interval '60 days', now() - interval '59 days'
FROM (VALUES
    (1, 'Chargers', 'chargers'),
    (2, 'Keyboards', 'keyboards'),
    (3, 'Monitors', 'monitors'),
    (4, 'Headphones', 'headphones'),
    (5, 'Speakers', 'speakers'),
    (6, 'Power Banks', 'power-banks'),
    (7, 'Mice', 'mice'),
    (8, 'Webcams', 'webcams'),
    (9, 'Storage', 'storage'),
    (10, 'Adapters', 'adapters')
) AS seed(n, name, slug)
ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, slug = EXCLUDED.slug,
    description = EXCLUDED.description, approval_status = EXCLUDED.approval_status,
    is_active = EXCLUDED.is_active, display_order = EXCLUDED.display_order,
    submitted_at = EXCLUDED.submitted_at, reviewed_at = EXCLUDED.reviewed_at;

WITH products AS (
    SELECT n,
           ('51000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid AS id,
           ('52000000-0000-4000-8000-' || lpad((((n - 1) % 10) + 1)::text, 12, '0'))::uuid AS brand_id,
           ('53000000-0000-4000-8000-' || lpad((((n - 1) % 10) + 1)::text, 12, '0'))::uuid AS category_id,
           (ARRAY['USB-C GaN Charger', 'Wireless Mechanical Keyboard', '4K UHD Monitor',
                  'Bluetooth Noise-Cancelling Headphones', 'Portable Bluetooth Speaker',
                  'Fast-Charge Power Bank', 'Ergonomic Wireless Mouse', 'Full HD Webcam',
                  'Portable SSD', 'USB-C Multiport Adapter'])[((n - 1) % 10) + 1]
               || ' Model ' || lpad(n::text, 2, '0') AS name,
           (ARRAY['usb-c-gan-charger', 'wireless-mechanical-keyboard', '4k-uhd-monitor',
                  'bluetooth-noise-cancelling-headphones', 'portable-bluetooth-speaker',
                  'fast-charge-power-bank', 'ergonomic-wireless-mouse', 'full-hd-webcam',
                  'portable-ssd', 'usb-c-multiport-adapter'])[((n - 1) % 10) + 1]
               || '-model-' || lpad(n::text, 2, '0') AS slug
    FROM generate_series(1, 50) AS series(n)
)
INSERT INTO products (id, brand_id, category_id, name, slug, description, approval_status, submitted_at, reviewed_at, reviewed_by_user_id)
SELECT id, brand_id, category_id, name, slug,
       name || ' with reliable everyday performance, a manufacturer warranty, and two seller-configured variants.',
       'APPROVED', now() - interval '30 days', now() - interval '29 days',
       '30000000-0000-4000-8000-000000000001'
FROM products
ON CONFLICT (id) DO UPDATE SET brand_id = EXCLUDED.brand_id, category_id = EXCLUDED.category_id,
    name = EXCLUDED.name, slug = EXCLUDED.slug, description = EXCLUDED.description,
    approval_status = EXCLUDED.approval_status, submitted_at = EXCLUDED.submitted_at,
    reviewed_at = EXCLUDED.reviewed_at, reviewed_by_user_id = EXCLUDED.reviewed_by_user_id;

WITH seeded AS (
    SELECT n, ('51000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid AS product_id,
           CASE (n - 1) % 3
             WHEN 0 THEN '40000000-0000-4000-8000-000000000001'::uuid
             WHEN 1 THEN '40000000-0000-4000-8000-000000000002'::uuid
             ELSE '40000000-0000-4000-8000-000000000003'::uuid
           END AS seller_id,
           (ARRAY['USB-C GaN Charger', 'Wireless Mechanical Keyboard', '4K UHD Monitor',
                  'Bluetooth Noise-Cancelling Headphones', 'Portable Bluetooth Speaker',
                  'Fast-Charge Power Bank', 'Ergonomic Wireless Mouse', 'Full HD Webcam',
                  'Portable SSD', 'USB-C Multiport Adapter'])[((n - 1) % 10) + 1]
               || ' Model ' || lpad(n::text, 2, '0') AS name
    FROM generate_series(1, 50) AS series(n)
)
INSERT INTO product_listings
    (id, product_id, seller_id, title, description, listing_status, submitted_at, reviewed_at, reviewed_by_user_id)
SELECT ('54000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, product_id, seller_id,
       name || ' - demo seller offer', 'Demo listing with two fully specified variants.',
       CASE WHEN n % 2 = 0 THEN 'APPROVED' ELSE 'PENDING_REVIEW' END,
       now() - ((n % 20) + 1) * interval '1 day',
       CASE WHEN n % 2 = 0 THEN now() - interval '1 day' ELSE NULL END,
       CASE WHEN n % 2 = 0 THEN '30000000-0000-4000-8000-000000000001'::uuid ELSE NULL END
FROM seeded
ON CONFLICT (id) DO UPDATE SET product_id = EXCLUDED.product_id, seller_id = EXCLUDED.seller_id,
    title = EXCLUDED.title, description = EXCLUDED.description,
    listing_status = EXCLUDED.listing_status, submitted_at = EXCLUDED.submitted_at,
    reviewed_at = EXCLUDED.reviewed_at, reviewed_by_user_id = EXCLUDED.reviewed_by_user_id;

WITH sku_rows AS (
    SELECT n, variant,
           ('55000000-0000-4000-8000-' || lpad((n * 10 + variant)::text, 12, '0'))::uuid AS id,
           ('54000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid AS listing_id
    FROM generate_series(1, 50) AS series(n)
    CROSS JOIN generate_series(1, 2) AS variants(variant)
)
INSERT INTO skus (id, listing_id, seller_sku, price, currency, sku_status)
SELECT id, listing_id,
       'DEMO-' || lpad(n::text, 3, '0') || '-V' || variant,
       (199000 + n * 17000 + variant * 50000)::numeric(19, 4),
       'VND', 'ACTIVE'
FROM sku_rows
ON CONFLICT (id) DO UPDATE SET listing_id = EXCLUDED.listing_id,
    seller_sku = EXCLUDED.seller_sku, price = EXCLUDED.price,
    currency = EXCLUDED.currency, sku_status = EXCLUDED.sku_status;

COMMIT;
