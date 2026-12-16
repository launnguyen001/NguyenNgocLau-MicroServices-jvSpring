ALTER TABLE seller_payout_accounts
    ADD COLUMN verification_note TEXT,
    ADD COLUMN reviewed_at TIMESTAMPTZ,
    ADD COLUMN reviewed_by UUID REFERENCES users (id);
