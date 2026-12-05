# Product Service API

Base path: `/api/v1`. IDs are UUIDs. Pagination uses Spring Data parameters `page`, `size`, and `sort`. POST returns `201 Created` with a `Location` header, successful PUT returns `200 OK`, and DELETE returns `204 No Content`.

## Implemented PostgreSQL APIs

| Resource | Collection / nested routes | Item routes |
|---|---|---|
| Brand | `GET, POST /brands` | `GET, PUT, DELETE /brands/{id}` |
| Category | `GET, POST /categories` | `GET, PUT, DELETE /categories/{id}` |
| Product | `GET, POST /products` | `GET, PUT, DELETE /products/{id}` |
| Seller Listing | `GET, POST /listings` | `GET, PUT, DELETE /listings/{id}` |
| Listing media | `POST /listing-media`, `GET /listings/{listingId}/media` | `GET, PUT, DELETE /listing-media/{id}` |
| Listing highlights | `POST /listing-highlights`, `GET /listings/{listingId}/highlights` | `GET, PUT, DELETE /listing-highlights/{id}` |
| SKU | `POST /skus`, `GET /listings/{listingId}/skus` | `GET, PUT, DELETE /skus/{id}` |

Collection GET routes for Brand, Category, Product, and Listing return paginated Spring `Page` responses. Nested media/highlight/SKU routes return ordered or associated lists.

## Implemented domain constraints

- Brand, Category, and Product records start in `PENDING_REVIEW`.
- Category parent must exist; direct self-parenting is rejected.
- Product must reference an existing Brand and Category in this service.
- Seller Listing can only be created for an `APPROVED` Product. Seller ID is an external User Service identifier.
- A seller can have at most one Listing for a given Product.
- Listing content, media, highlights, and SKUs can only be changed while the Listing is `DRAFT` or `REJECTED`.
- Listing media supports `IMAGE` and `VIDEO`; the database partial unique index enforces at most one primary media item per Listing.
- SKU price is stored in PostgreSQL as `NUMERIC(19,4)`; currency must be three uppercase letters. Flexible SKU specifications are not yet implemented.

Validation failures return `400`, missing resources return `404`, and database constraint conflicts return `409`. DTOs are used at the API boundary; JPA entities are not returned directly.

## Not implemented yet

The Flyway schema exists, but API/Entity/Repository/Service layers remain to be implemented for:

- Inventory aggregate: `inventories`
- Inventory reservation lifecycle: `inventory_reservations`
- Append-only stock ledger: `inventory_movements`
- Reviews and attachments: `reviews`, `review_images`
- MongoDB SKU specification documents and category templates.

Inventory must not be exposed as unrestricted CRUD. Stock mutations must lock the inventory row and create append-only movements; reservations must use reserve, release, and commit operations with idempotency.

## Service boundaries

PostgreSQL is authoritative for catalog, listings, SKU price, and inventory. Seller, customer, order, and admin user IDs are external identifiers; this service does not create cross-service foreign keys. Authentication/authorization and admin approval actions are not included in the current CRUD implementation.
