# User Service API
Base path: \`/api/v1\`. IDs are UUIDs. JWT subject is the authenticated \`user_id\`; clients must never choose the acting user ID.

## Authentication
| Method | Route | Access | Purpose |
|---|---|---|---|
| POST | \`/auth/register\` | Public | Register CUSTOMER with email or E.164 phone, profile and BCrypt credential; returns access token |
| POST | \`/auth/login\` | Public | Login with email or phone plus password |
| POST | \`/auth/refresh\` | Authenticated | Issue a fresh short-lived access token with current roles and seller memberships |
| POST | \`/auth/change-password\` | Authenticated | Verify current password and replace BCrypt hash |

Passwords must contain 10–72 characters. Access tokens are short-lived. Existing stateless JWTs remain valid until expiry after a password change or account status change; use a short TTL.

## Current account
| Method | Route | Purpose |
|---|---|---|
| GET | \`/me\` | Read own account and profile |
| PUT | \`/me/contact\` | Update own email and/or E.164 phone; uniqueness is checked |
| PUT | \`/me/profile\` | Update own display name/avatar |
| GET/POST | \`/me/addresses\` | List/create own shipping/billing addresses |
| PUT/DELETE | \`/me/addresses/{addressId}\` | Update/delete own address |

The acting user is derived from JWT \`sub\`, never from a request body or path parameter. Address records support separate default-shipping and default-billing flags.

## User administration
The \`/users\` CRUD endpoints are ADMIN-only. They support paginated listing, account/profile updates and soft-close. Customer self-service must use \`/me\`; credential hashes are never returned.

## Seller accounts and warehouses
A seller is represented by \`seller_profiles\` and \`seller_memberships\`; an active seller capability is granted when a seller profile and membership are active. Creating a shop binds OWNER membership to the JWT subject; a client cannot nominate another user as owner. The service grants the SELLER capability role, while concrete access remains scoped by membership.

Seller profile updates require active membership. Only ADMIN may change seller account/verification statuses or close a seller. Seller address types are BUSINESS, WAREHOUSE and RETURN. A seller can keep multiple warehouses and designate one default per address type.

- \`GET/POST /sellers/{sellerId}/addresses\`
- \`GET/PUT/DELETE /sellers/{sellerId}/addresses/{addressId}\`

Seller address operations require active membership. Payout account operations require OWNER/MANAGER (or ADMIN); payout references are AES-256-GCM encrypted and responses expose only the last four characters.

## Downstream integration
- \`GET /sellers/{sellerId}/members/{userId}/active\` is scoped so a user can check only their own membership; ADMIN may check any user.
- Product Service uses membership checks for seller ownership. Seller IDs identify the target shop, not the acting user.
- Order and Shipping copy recipient/address values into immutable snapshots at order/shipment creation; they must not rely on mutable address rows afterward.
- User Service owns identity, credentials, profiles, seller memberships, contact addresses and encrypted payout destination references. Finance owns wallet balances, ledger and payout execution.

## Existing CRUD routes
User admin: \`POST/GET /users\`, \`GET/PUT/DELETE /users/{id}\`, \`PUT /users/{id}/profile\`.
Seller: \`POST/GET /sellers\`, \`GET/PUT/DELETE /sellers/{id}\`.
