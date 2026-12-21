-- Order reservations are business holds and remain active until an explicit
-- Order lifecycle command commits or releases them. They must not expire by clock.
DROP INDEX IF EXISTS ix_inventory_reservations_expiry;
ALTER TABLE inventory_reservations DROP COLUMN expires_at;
