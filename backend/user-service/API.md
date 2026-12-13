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


## Seller membership management

Membership is scoped to the composite key \`(seller_id, user_id)\`. The authenticated actor always comes from JWT \`sub\`; the path \`sellerId\` selects the target shop. The client cannot submit an acting \`userId\`.

| Method | Route | Access | Purpose |
|---|---|---|---|
| GET | \`/me/seller-memberships\` | Authenticated | Current user's active seller memberships and roles |
| GET | \`/me/seller-invitations\` | Authenticated | Invitations addressed to the current user |
| POST | \`/me/seller-invitations/{sellerId}/accept\` | Invited user | Accept own invitation; SELLER capability is synchronized |
| GET | \`/sellers/{sellerId}/members\` | OWNER/MANAGER | List members and invitation states |
| POST | \`/sellers/{sellerId}/members\` | OWNER/MANAGER | Invite an existing active account by email or E.164 phone |
| PATCH | \`/sellers/{sellerId}/members/{userId}/role\` | OWNER | Change MANAGER/STAFF; OWNER assignment requires transfer |
| PATCH | \`/sellers/{sellerId}/members/{userId}/status\` | OWNER; MANAGER for STAFF | Suspend/reactivate an accepted member |
| DELETE | \`/sellers/{sellerId}/members/{userId}\` | OWNER; MANAGER for STAFF | Revoke membership (soft state REMOVED) |
| POST | \`/sellers/{sellerId}/members/{userId}/transfer-ownership\` | OWNER | Atomically demote current OWNER to MANAGER and promote an active member |
| GET | \`/sellers/{sellerId}/members/{userId}/active\` | Self or ADMIN | Compatibility membership check for Product Service |
| GET | \`/sellers/{sellerId}/members/{userId}/permissions/{permissionCode}\` | Self or ADMIN | Authoritative role-scoped permission check for downstream services |

Role policy:
- OWNER: all seller operations, member administration, ownership transfer and payout mutation.
- MANAGER: seller profile and warehouse management, listing/SKU management, order/shipping operations, member invitations and staff administration; payout read only.
- STAFF: listing and inventory read, order fulfillment, shipping operations and review read; no seller profile, warehouse, payout or membership administration.
- MANAGER may invite, suspend and remove STAFF only. Only OWNER may invite MANAGER, change roles or transfer ownership.
- Invitations are created for an existing active user account and remain INVITED until that user accepts. An operator cannot activate an invitation on the invitee's behalf.
- The current OWNER cannot be suspended, removed or demoted through role/status endpoints. Ownership transfer is the only handover path; the database partial unique index preserves at most one ACTIVE OWNER.
- Removing or suspending the last active seller membership removes the global SELLER capability role only when the user has no other active seller membership.

## Checkout and address contracts

- \`GET /me/addresses/{addressId}\` returns only an address owned by the authenticated customer. Order Service must not use ADMIN-only \`/users/{userId}/addresses/{addressId}\` for customer checkout.
- \`GET /sellers/{sellerId}/addresses/pickup\` returns only the selected warehouse/business origin fields needed for carrier quoting. It deliberately omits seller contact name and phone. Full seller address CRUD remains OWNER/MANAGER-only.
- Order Service snapshots customer delivery and seller pickup values when creating an order/shipment. Subsequent address edits do not rewrite existing orders.
- Product Service checks \`listing:manage\` for seller listing mutations and \`listing:read\` for seller-side listing visibility.
- Order Service checks \`order:read\` for seller order queries and \`order:manage\` for confirm/reject actions.
- Shipping Service checks \`shipping:read\` against User Service before returning seller shipment operations. The JWT \`seller_ids\` claim is only a candidate list; current membership permission remains authoritative.

