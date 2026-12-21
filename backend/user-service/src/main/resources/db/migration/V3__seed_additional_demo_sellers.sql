-- Two extra demo sellers for the Product Service catalog seeder.
-- Authentication credentials are supplied by DemoCredentialSeeder when the
-- corresponding DEMO_SELLER_2_PASSWORD / DEMO_SELLER_3_PASSWORD is configured.
INSERT INTO users (id, email, account_status) VALUES
    ('30000000-0000-4000-8000-000000000004', 'seller2@example.test', 'ACTIVE'),
    ('30000000-0000-4000-8000-000000000005', 'seller3@example.test', 'ACTIVE')
ON CONFLICT (id) DO NOTHING;

INSERT INTO user_profiles (user_id, display_name, avatar_url) VALUES
    ('30000000-0000-4000-8000-000000000004', 'Demo Seller Two', NULL),
    ('30000000-0000-4000-8000-000000000005', 'Demo Seller Three', NULL)
ON CONFLICT (user_id) DO NOTHING;

INSERT INTO user_roles (user_id, role_id)
SELECT seed.user_id, role.id
FROM (VALUES
    ('30000000-0000-4000-8000-000000000004'::uuid),
    ('30000000-0000-4000-8000-000000000005'::uuid)
) AS seed(user_id)
JOIN roles role ON role.role_code = 'SELLER'
ON CONFLICT DO NOTHING;

INSERT INTO seller_profiles
    (id, slug, display_name, legal_name, verification_status, account_status)
VALUES
    ('40000000-0000-4000-8000-000000000002', 'demo-seller-two', 'Demo Seller Two Store', 'Demo Seller Two Company', 'VERIFIED', 'ACTIVE'),
    ('40000000-0000-4000-8000-000000000003', 'demo-seller-three', 'Demo Seller Three Store', 'Demo Seller Three Company', 'VERIFIED', 'ACTIVE')
ON CONFLICT (id) DO NOTHING;

INSERT INTO seller_memberships (seller_id, user_id, member_role, membership_status) VALUES
    ('40000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000004', 'OWNER', 'ACTIVE'),
    ('40000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000005', 'OWNER', 'ACTIVE')
ON CONFLICT (seller_id, user_id) DO NOTHING;
