# Product Service API

Base path: `/api/v1`. IDs are UUIDs. Pagination uses Spring Data parameters `page`, `size`, and `sort`. POST returns `201 Created` with a `Location` header, successful PUT returns `200 OK`, and DELETE returns `204 No Content`.

## Implemented PostgreSQL CRUD

| Resource | Collection routes | Item routes | Notes |
|---|---|---|---|
| Brand | `GET, POST /brands` | `GET, PUT, DELETE /brands/{id}` | New records start as `PENDING_REVIEW`. |
| Category | `GET, POST /categories` | `GET, PUT, DELETE /categories/{id}` | Supports optional `parentCategoryId`; self-parenting is rejected. |
| Product | `GET, POST /products` | `GET, PUT, DELETE /products/{id}` | Requires existing local `brandId` and `categoryId`; new records start as `PENDING_REVIEW`. |

All three collection GET routes return a paginated Spring `Page`. DTOs are used for request/response boundaries; JPA entities are not returned directly. Validation errors return `400`, missing resources return `404`, and database constraint conflicts return `409`.

## Planned PostgreSQL resources

The schema exists in Flyway V1, but CRUD endpoints and JPA mappings are not implemented yet for:

- Seller Listings: `product_listings`
- Seller media: `listing_media` (supports IMAGE and VIDEO)
- Seller highlights: `listing_highlights`
- Seller SKUs and prices: `skus`
- Inventory aggregate: `inventories`
- Inventory reservation lifecycle: `inventory_reservations`
- Append-only stock ledger: `inventory_movements`
- Reviews and attachments: `reviews`, `review_images`

Inventory movements will be read-only for ordinary CRUD; stock changes must use domain operations that create compensating/append-only movements. Reservations must use reserve, release, and commit operations rather than unrestricted updates.

## MongoDB

The flexible SKU specification document model and endpoints are not implemented yet. Mongo documents will reference PostgreSQL SKU IDs as values only; no cross-database foreign key exists.

## Service boundaries

PostgreSQL is authoritative for catalog, listings, SKU price, and inventory. Seller, customer, order, and admin user IDs are external identifiers; this service does not create cross-service foreign keys. Authentication/authorization and admin approval actions are not included in the current CRUD implementation.
