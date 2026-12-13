# User Service API
Base path: `/api/v1`. IDs are UUIDs. JWT subject is the authenticated `user_id`; clients must never choose the acting user ID.

## Authentication
| Method | Route | Access | Purpose |
|---|---|---|---|
| POST | `/auth/register` | Public | Register CUSTOMER with email or E.164 phone, profile and BCrypt credential; returns access token |
| POST | `/auth/login` | Public | Login with email or phone plus password |
| POST | `/auth/change-password` | Authenticated | Verify current password and replace BCrypt hash |

Passwords must contain 10–72 characters. Access tokens are short-lived; password changes do not retroactively invalidate already-issued stateless JWTs, so keep access-token TTL short.

## Current account
| Method | Route | Purpose |
|---|---|---|
| GET | `/me` | Read own account and profile |
| PUT | `/me/profile` | Update own display name/avatar |
| GET/POST | `/me/addresses` | List/create own shipping/billing addresses |
| PUT/DELETE | `/me/addresses/{addressId}` | Update/delete own address |

The acting user is derived from JWT `sub`, never from a request body or path parameter. Address records support separate default-shipping and default-billing flags.

## User administration
The existing `/users` CRUD endpoints are administrative operations and must be restricted to ADMIN. User/Seller DELETE means soft-close; never expose credential hashes.

## Seller accounts
A seller is represented by `seller_profiles` and `seller_memberships`; an active seller account requires an ACTIVE seller profile and ACTIVE membership. A seller may have OWNER, MANAGER and STAFF members. Seller address types are BUSINESS, WAREHOUSE and RETURN. Warehouse addresses are seller-owned and may be multiple, with one default per address type.

Existing seller address and payout account CRUD routes:
- `/sellers/{sellerId}/addresses`
- `/sellers/{sellerId}/payout-accounts`

Mutations must verify that JWT subject has an active membership with the required membership role for the target seller. Seller IDs identify the target shop, not the acting user.

## Downstream integration
- Product Service may use an authenticated internal membership-check endpoint to verify an active seller membership.
- Order and Shipping must copy recipient/address values into immutable snapshots at order/shipment creation; never rely on mutable address rows afterward.
- User Service owns identity, credentials, profiles, seller memberships, contact addresses and encrypted payout destination references. Finance owns wallet balances, ledger and payout execution.

## Existing CRUD routes
User admin: `POST/GET /users`, `GET/PUT/DELETE /users/{id}`, `PUT /users/{id}/profile`.
Seller: `POST/GET /sellers`, `GET/PUT/DELETE /sellers/{id}`.
Payout references are encrypted using AES-256-GCM and responses expose only last four characters.
