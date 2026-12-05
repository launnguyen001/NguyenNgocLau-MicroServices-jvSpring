# User Service API

Base path: `/api/v1`. Identifiers are UUIDs. Authentication uses stateless JWT access tokens. Send `Authorization: Bearer <accessToken>` to protected endpoints.

## Authentication

| Method | Route | Access | Behavior |
|---|---|---|---|
| POST | `/auth/register` | Public | Register a customer, create profile + BCrypt credential, assign CUSTOMER role, return JWT |
| POST | `/auth/login` | Public | Authenticate by email or E.164 phone and return JWT |

Register request:
```json
{"email":"customer@example.com","phoneE164":"+84901234567","displayName":"Customer","password":"StrongPass123"}
```

Login request:
```json
{"identifier":"customer@example.com","password":"StrongPass123"}
```

Auth response contains `tokenType`, `accessToken`, `expiresAt`, and a safe `user` representation. Passwords are BCrypt-hashed; password hashes are never serialized. Registration always assigns CUSTOMER; public registration cannot choose ADMIN or another privileged role.

## User and profile

| Method | Route | Behavior |
|---|---|---|
| POST | `/users` | Create user and initial profile (administrative/internal workflow) |
| GET | `/users?page=0&size=20` | Paginated list |
| GET | `/users/{id}` | Read user and profile |
| PUT | `/users/{id}` | Update email, phone, account status |
| PUT | `/users/{id}/profile` | Create/update profile |
| DELETE | `/users/{id}` | Soft-close account: status becomes CLOSED |

## User address

| Method | Route | Behavior |
|---|---|---|
| GET, POST | `/users/{userId}/addresses` | List/create |
| GET, PUT, DELETE | `/users/{userId}/addresses/{id}` | Read/update/delete |

## Seller

| Method | Route | Behavior |
|---|---|---|
| POST | `/sellers` | Create seller and initial active OWNER membership |
| GET | `/sellers?page=0&size=20` | Paginated list |
| GET | `/sellers/{id}` | Read seller |
| PUT | `/sellers/{id}` | Update profile and basic statuses |
| DELETE | `/sellers/{id}` | Soft-close seller: status becomes CLOSED |

## Seller address

| Method | Route | Behavior |
|---|---|---|
| GET, POST | `/sellers/{sellerId}/addresses` | List/create BUSINESS, WAREHOUSE, RETURN |
| GET, PUT, DELETE | `/sellers/{sellerId}/addresses/{id}` | Read/update/delete |

## Seller payout account

| Method | Route | Behavior |
|---|---|---|
| GET, POST | `/sellers/{sellerId}/payout-accounts` | List/create payout destination |
| GET, PUT, DELETE | `/sellers/{sellerId}/payout-accounts/{id}` | Read/update/delete; update resets verification to PENDING |

## Security and data rules

- JWT secret: set `USER_JWT_SECRET_BASE64` to Base64 of at least 32 cryptographically random bytes. Set `USER_JWT_EXPIRATION_SECONDS` (default 3600).
- Use HTTPS. Do not log passwords, access tokens, or payout request bodies.
- Payout references remain AES-256-GCM encrypted; configure `USER_PAYOUT_ENCRYPTION_KEY_BASE64` separately from the JWT secret.
- User and Seller DELETE are soft-close; address and payout DELETE physically delete records.
- JWT authentication is enabled for all non-auth endpoints. Fine-grained ownership/admin authorization and role/permission management remain separate follow-up work; do not expose these CRUD endpoints publicly until those policies are implemented.
- Order and Shipping must copy address values into immutable snapshots; they must not rely on mutable address rows after checkout/shipment creation.

## HTTP conventions

POST returns 201; GET/PUT returns 200; DELETE returns 204; missing resources 404; validation 400; uniqueness conflicts 409; missing/invalid/expired JWT 401.
