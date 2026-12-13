# User Service CRUD API
Base path: `/api/v1`. All identifiers are UUIDs. Login tokens include the authenticated user ID, role/permission authorities, and active seller membership IDs (`seller_ids`) for downstream ownership checks. Most CRUD endpoints in this service still have no authentication or authorization and must remain behind a trusted development network/gateway.

| Resource | Method + route | Behavior |
|---|---|---|
| User | POST `/users` | Create user and initial profile |
| User | GET `/users?page=0&size=20` | Paginated list |
| User | GET `/users/{id}` | Read user and profile |
| User | PUT `/users/{id}` | Update email, phone, account status |
| Profile | PUT `/users/{id}/profile` | Create/update profile |
| User | DELETE `/users/{id}` | Soft-close: status becomes CLOSED |
| User address | GET/POST `/users/{userId}/addresses` | List/create |
| User address | GET/PUT/DELETE `/users/{userId}/addresses/{id}` | Read/update/delete |
| User address | PUT/DELETE `/users/{userId}/addresses/{id}` | Update/delete |
| Seller | POST `/sellers` | Create seller and initial active OWNER membership |
| Seller | GET `/sellers?page=0&size=20` | Paginated list |
| Seller | GET `/sellers/{id}` | Read seller |
| Seller | PUT `/sellers/{id}` | Update profile and basic statuses |
| Seller | DELETE `/sellers/{id}` | Soft-close: status becomes CLOSED |

Seller collection and detail reads are public for guest storefront browsing. These routes return `SellerPublicResponse` (`id`, `slug`, `displayName`, account/verification status, creation time); legal name and mutable seller operations remain private.
| Seller address | GET/POST `/sellers/{sellerId}/addresses` | List/create BUSINESS, WAREHOUSE, RETURN |
| Seller address | GET/PUT/DELETE `/sellers/{sellerId}/addresses/{id}` | Read/update/delete |
| Seller address | PUT/DELETE `/sellers/{sellerId}/addresses/{id}` | Update/delete |
| Payout account | GET/POST `/sellers/{sellerId}/payout-accounts` | List/create payout destination |
| Payout account | GET/PUT/DELETE `/sellers/{sellerId}/payout-accounts/{id}` | Read/update/delete; update resets verification to PENDING |
| Payout account | PUT `/sellers/{sellerId}/payout-accounts/{id}` | Replace destination; resets verification to PENDING |
| Payout account | DELETE `/sellers/{sellerId}/payout-accounts/{id}` | Delete |

## Security and data rules
- Payout references are encrypted by the application using AES-256-GCM. Configure `USER_PAYOUT_ENCRYPTION_KEY_BASE64` as Base64 of exactly 32 random bytes and `USER_PAYOUT_ENCRYPTION_KEY_VERSION` (default `v1`). The application fails the payout-create request if the key is absent/invalid; it does not store plaintext. Responses contain only the last four characters.
- Use HTTPS for requests containing payout account references. Do not log request bodies.
- Never return password hashes or payout ciphertext.
- Order and Shipping must copy address values into immutable snapshots; they must not rely on mutable address rows after checkout/shipment creation.
- User and Seller DELETE are soft-close; address and payout DELETE physically delete records.
- Default-address uniqueness is enforced by database partial unique indexes; services clear an existing default before assigning a replacement.

## HTTP conventions
POST returns 201 with Location; GET/PUT returns 200; DELETE returns 204; missing resources 404; validation 400; uniqueness/FK conflicts 409.

## Deferred
Login/password credential workflows, role/permission CRUD and enforcement, granular authorization, KYC, membership lifecycle management beyond initial OWNER creation, and payout verification/default-account management.
