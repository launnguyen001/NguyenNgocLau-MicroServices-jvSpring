-- Deterministic demo identities and RBAC baseline.
-- These are non-production example.test accounts; authentication credentials are intentionally not seeded here.

INSERT INTO roles (id, role_code, description) VALUES
    ('10000000-0000-4000-8000-000000000003', 'SELLER', 'Marketplace seller')
ON CONFLICT (role_code) DO NOTHING;

INSERT INTO permissions (id, permission_code, description) VALUES
    ('20000000-0000-4000-8000-000000000001', 'catalog:read', 'Read public product catalog'),
    ('20000000-0000-4000-8000-000000000002', 'brand:manage', 'Create, update and delete brands'),
    ('20000000-0000-4000-8000-000000000003', 'category:manage', 'Create, update and delete categories'),
    ('20000000-0000-4000-8000-000000000004', 'product:manage', 'Create, update and delete catalog products'),
    ('20000000-0000-4000-8000-000000000005', 'listing:manage', 'Manage seller-owned listings'),
    ('20000000-0000-4000-8000-000000000006', 'listing:moderate', 'Moderate marketplace listings'),
    ('20000000-0000-4000-8000-000000000007', 'sku:manage', 'Manage SKUs belonging to seller listings'),
    ('20000000-0000-4000-8000-000000000008', 'inventory:read', 'Read inventory'),
    ('20000000-0000-4000-8000-000000000009', 'inventory:adjust', 'Adjust inventory'),
    ('20000000-0000-4000-8000-000000000010', 'inventory:reserve', 'Create and manage inventory reservations'),
    ('20000000-0000-4000-8000-000000000011', 'review:read', 'Read product reviews'),
    ('20000000-0000-4000-8000-000000000012', 'review:create', 'Create product reviews'),
    ('20000000-0000-4000-8000-000000000013', 'review:manage-own', 'Update and delete own product reviews'),
    ('20000000-0000-4000-8000-000000000014', 'review:moderate', 'Moderate product reviews'),
    ('20000000-0000-4000-8000-000000000015', 'listing-media:manage', 'Manage media for seller-owned listings'),
    ('20000000-0000-4000-8000-000000000016', 'listing-highlight:manage', 'Manage highlights for seller-owned listings'),
    ('20000000-0000-4000-8000-000000000017', 'sku-specification:manage', 'Manage SKU specifications')
ON CONFLICT (permission_code) DO NOTHING;

-- ADMIN: full catalog administration, listing/review moderation and inventory operations.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.role_code = 'ADMIN'
  AND p.permission_code IN (
    'catalog:read', 'brand:manage', 'category:manage', 'product:manage',
    'listing:moderate', 'sku:manage', 'inventory:read', 'inventory:adjust',
    'inventory:reserve', 'review:read', 'review:moderate',
    'listing-media:manage', 'listing-highlight:manage', 'sku-specification:manage'
  )
ON CONFLICT DO NOTHING;

-- SELLER: catalog is read-only; seller-specific resources are scoped in Product Service.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.role_code = 'SELLER'
  AND p.permission_code IN (
    'catalog:read', 'listing:manage', 'sku:manage', 'inventory:read',
    'inventory:adjust', 'inventory:reserve', 'review:read',
    'listing-media:manage', 'listing-highlight:manage', 'sku-specification:manage'
  )
ON CONFLICT DO NOTHING;

-- CUSTOMER: browse catalog and manage own reviews.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.role_code = 'CUSTOMER'
  AND p.permission_code IN ('catalog:read', 'review:read', 'review:create', 'review:manage-own')
ON CONFLICT DO NOTHING;

INSERT INTO users (id, email, phone_e164, account_status) VALUES
    ('30000000-0000-4000-8000-000000000001', 'admin@example.test', NULL, 'ACTIVE'),
    ('30000000-0000-4000-8000-000000000002', 'customer@example.test', NULL, 'ACTIVE'),
    ('30000000-0000-4000-8000-000000000003', 'seller@example.test', NULL, 'ACTIVE')
ON CONFLICT (id) DO NOTHING;

INSERT INTO user_profiles (user_id, display_name, avatar_url) VALUES
    ('30000000-0000-4000-8000-000000000001', 'Demo Administrator', NULL),
    ('30000000-0000-4000-8000-000000000002', 'Demo Customer', NULL),
    ('30000000-0000-4000-8000-000000000003', 'Demo Seller Owner', NULL)
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id
FROM (VALUES
    ('30000000-0000-4000-8000-000000000001'::uuid, 'ADMIN'),
    ('30000000-0000-4000-8000-000000000002'::uuid, 'CUSTOMER'),
    ('30000000-0000-4000-8000-000000000003'::uuid, 'SELLER')
) AS seed(user_id, role_code)
JOIN roles r ON r.role_code = seed.role_code
JOIN users u ON u.id = seed.user_id
ON CONFLICT DO NOTHING;

INSERT INTO seller_profiles (id, slug, display_name, legal_name, verification_status, account_status) VALUES
    ('40000000-0000-4000-8000-000000000001', 'demo-seller', 'Demo Seller Store', 'Demo Seller Company', 'VERIFIED', 'ACTIVE')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seller_memberships (seller_id, user_id, member_role, membership_status) VALUES
    ('40000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000003', 'OWNER', 'ACTIVE')
ON CONFLICT (seller_id, user_id) DO NOTHING;
