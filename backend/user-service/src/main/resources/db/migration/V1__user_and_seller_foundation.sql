CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(320),
    phone_e164 VARCHAR(16),
    account_status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_users_identifier CHECK (email IS NOT NULL OR phone_e164 IS NOT NULL),
    CONSTRAINT ck_users_account_status CHECK (account_status IN ('ACTIVE', 'LOCKED', 'SUSPENDED', 'CLOSED'))
);

CREATE UNIQUE INDEX ux_users_email_ci ON users (lower(email)) WHERE email IS NOT NULL;
CREATE UNIQUE INDEX ux_users_phone_e164 ON users (phone_e164) WHERE phone_e164 IS NOT NULL;

CREATE TABLE user_profiles (
    user_id UUID PRIMARY KEY REFERENCES users (id),
    display_name VARCHAR(120) NOT NULL,
    avatar_url TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE user_credentials (
    user_id UUID PRIMARY KEY REFERENCES users (id),
    password_hash VARCHAR(255) NOT NULL,
    password_changed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    password_reset_required BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE user_auth_identities (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id),
    provider VARCHAR(32) NOT NULL,
    provider_subject VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_auth_provider_subject UNIQUE (provider, provider_subject)
);

CREATE INDEX ix_user_auth_identities_user_id ON user_auth_identities (user_id);

CREATE TABLE roles (
    id UUID PRIMARY KEY,
    role_code VARCHAR(48) NOT NULL UNIQUE,
    description VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE permissions (
    id UUID PRIMARY KEY,
    permission_code VARCHAR(96) NOT NULL UNIQUE,
    description VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE user_roles (
    user_id UUID NOT NULL REFERENCES users (id),
    role_id UUID NOT NULL REFERENCES roles (id),
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE role_permissions (
    role_id UUID NOT NULL REFERENCES roles (id),
    permission_id UUID NOT NULL REFERENCES permissions (id),
    PRIMARY KEY (role_id, permission_id)
);

INSERT INTO roles (id, role_code, description) VALUES
    ('10000000-0000-4000-8000-000000000001', 'CUSTOMER', 'Marketplace customer'),
    ('10000000-0000-4000-8000-000000000002', 'ADMIN', 'Marketplace administrator');

CREATE TABLE seller_profiles (
    id UUID PRIMARY KEY,
    slug VARCHAR(100) NOT NULL UNIQUE,
    display_name VARCHAR(160) NOT NULL,
    legal_name VARCHAR(200),
    verification_status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
    account_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_seller_verification_status CHECK (verification_status IN ('DRAFT', 'PENDING_REVIEW', 'VERIFIED', 'REJECTED')),
    CONSTRAINT ck_seller_account_status CHECK (account_status IN ('PENDING', 'ACTIVE', 'SUSPENDED', 'CLOSED'))
);

CREATE TABLE seller_memberships (
    seller_id UUID NOT NULL REFERENCES seller_profiles (id),
    user_id UUID NOT NULL REFERENCES users (id),
    member_role VARCHAR(24) NOT NULL,
    membership_status VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    invited_by_user_id UUID REFERENCES users (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (seller_id, user_id),
    CONSTRAINT ck_seller_membership_role CHECK (member_role IN ('OWNER', 'MANAGER', 'STAFF')),
    CONSTRAINT ck_seller_membership_status CHECK (membership_status IN ('INVITED', 'ACTIVE', 'SUSPENDED', 'REMOVED'))
);

CREATE UNIQUE INDEX ux_seller_memberships_active_owner
    ON seller_memberships (seller_id)
    WHERE member_role = 'OWNER' AND membership_status = 'ACTIVE';

CREATE INDEX ix_seller_memberships_user_id ON seller_memberships (user_id);

CREATE TABLE user_addresses (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id),
    label VARCHAR(80),
    recipient_name VARCHAR(160) NOT NULL,
    recipient_phone_e164 VARCHAR(16) NOT NULL,
    country_code CHAR(2) NOT NULL,
    postal_code VARCHAR(20),
    region VARCHAR(120),
    city VARCHAR(120) NOT NULL,
    district VARCHAR(120),
    ward VARCHAR(120),
    address_line1 VARCHAR(255) NOT NULL,
    address_line2 VARCHAR(255),
    is_default_shipping BOOLEAN NOT NULL DEFAULT FALSE,
    is_default_billing BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ix_user_addresses_user_id ON user_addresses (user_id);
CREATE UNIQUE INDEX ux_user_addresses_default_shipping ON user_addresses (user_id) WHERE is_default_shipping;
CREATE UNIQUE INDEX ux_user_addresses_default_billing ON user_addresses (user_id) WHERE is_default_billing;

CREATE TABLE seller_addresses (
    id UUID PRIMARY KEY,
    seller_id UUID NOT NULL REFERENCES seller_profiles (id),
    address_type VARCHAR(24) NOT NULL,
    contact_name VARCHAR(160) NOT NULL,
    contact_phone_e164 VARCHAR(16) NOT NULL,
    country_code CHAR(2) NOT NULL,
    postal_code VARCHAR(20),
    region VARCHAR(120),
    city VARCHAR(120) NOT NULL,
    district VARCHAR(120),
    ward VARCHAR(120),
    address_line1 VARCHAR(255) NOT NULL,
    address_line2 VARCHAR(255),
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_seller_address_type CHECK (address_type IN ('BUSINESS', 'WAREHOUSE', 'RETURN'))
);

CREATE INDEX ix_seller_addresses_seller_id ON seller_addresses (seller_id);
CREATE UNIQUE INDEX ux_seller_addresses_default_by_type
    ON seller_addresses (seller_id, address_type)
    WHERE is_default;

CREATE TABLE seller_payout_accounts (
    id UUID PRIMARY KEY,
    seller_id UUID NOT NULL REFERENCES seller_profiles (id),
    provider_code VARCHAR(32) NOT NULL,
    account_holder_name VARCHAR(160) NOT NULL,
    account_reference_ciphertext TEXT NOT NULL,
    account_reference_last4 CHAR(4),
    encryption_key_version VARCHAR(80) NOT NULL,
    verification_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_payout_verification_status CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED', 'DISABLED'))
);

CREATE INDEX ix_seller_payout_accounts_seller_id ON seller_payout_accounts (seller_id);
CREATE UNIQUE INDEX ux_seller_payout_accounts_default
    ON seller_payout_accounts (seller_id)
    WHERE is_default AND verification_status = 'VERIFIED';
