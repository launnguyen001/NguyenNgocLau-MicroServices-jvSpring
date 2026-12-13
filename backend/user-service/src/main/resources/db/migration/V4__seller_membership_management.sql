-- Supporting index for seller member administration and lifecycle queries.
CREATE INDEX ix_seller_memberships_seller_status_role
    ON seller_memberships (seller_id, membership_status, member_role);

-- The existing partial unique index ux_seller_memberships_active_owner continues
-- to enforce at most one active OWNER per seller.
