# Product Service API

Base path: `/api/v1`. IDs are UUIDs. Paginated endpoints use Spring Data parameters `page`, `size`, and `sort`. POST returns `201 Created` with a `Location` header, successful PUT returns `200 OK`, and DELETE returns `204 No Content`.

## Catalog and seller listing

| Resource | Collection / nested routes | Item routes |
|---|---|---|
| Brand | `GET, POST /brands` | `GET, PUT, DELETE /brands/{id}` |
| Category | `GET, POST /categories` | `GET, PUT, DELETE /categories/{id}` |
| Product | `GET, POST /products`, `GET /products/search?q=...` | `GET, PUT, DELETE /products/{id}` |
| Seller Listing | `GET, POST /listings`, `GET /listings/search` | `GET, PUT, DELETE /listings/{id}` |
| Listing media | `POST /listing-media`, `GET /listings/{listingId}/media` | `GET, PUT, DELETE /listing-media/{id}` |
| Listing highlights | `POST /listing-highlights`, `GET /listings/{listingId}/highlights` | `GET, PUT, DELETE /listing-highlights/{id}` |
| SKU | `POST /skus`, `GET /listings/{listingId}/skus` | `GET, PUT, DELETE /skus/{id}` |
| SKU specifications (MongoDB) | `POST, GET /skus/{skuId}/specifications` | `PUT, DELETE /skus/{skuId}/specifications` |

## Marketplace Listing Search

`GET /api/v1/listings/search` searches the `listings-v1` OpenSearch projection. Supported parameters:

- `q`: full-text query over listing title, product name, brand, category, seller name, description, seller SKU, and indexed SKU attributes. Fuzzy matching uses OpenSearch `AUTO`.
- `brandId`, `categoryId`, `sellerId`: exact filters.
- `minPrice`, `maxPrice`: price range for the selected currency.
- `currency`: three-letter uppercase currency; defaults to `VND`.
- `sort`: `relevance`, `price_asc`, `price_desc`, `newest`, or `updated`.
- `page`, `size`: zero-based pagination; size defaults to 20 and is capped at 100.

Example: `GET /api/v1/listings/search?q=iphone&brandId={uuid}&minPrice=10000000&maxPrice=30000000&currency=VND&sort=price_asc&page=0&size=20`.

The response contains `items`, `total`, `page`, `size`, and OpenSearch `aggregations` for brands, categories, and sellers. Each item includes its denormalized product, listing, seller identity, SKU, media, and per-currency price range data.

Only listings with `listing_status = APPROVED`, whose Product, Brand, and Category are approved (and Brand/Category active), are indexed. Search applies the approved-listing filter again. The current service does not yet expose Listing moderation endpoints; an administrator workflow must set the existing status before a listing becomes searchable.

Seller display name and slug are copied from User Service at listing creation into `product_listings` for indexing. A seller profile rename requires a later refresh/synchronization from User Service.

OpenSearch is a derived read model. PostgreSQL remains authoritative for catalog, listing, SKU price, and inventory. Inventory availability is intentionally not treated as authoritative search data; reservation must validate stock against the inventory service data.

The listing index is created with explicit mappings when absent. A scheduled reconciliation re-reads all listing IDs and reindexes eligible records every `OPENSEARCH_LISTING_RECONCILE_DELAY_MS` (default 60 seconds), retrying transient indexing failures on the next run. It also removes stale listing documents whose PostgreSQL records no longer exist. Product documents in `products-v1` receive the same periodic upsert-and-stale-document cleanup through `OPENSEARCH_PRODUCT_RECONCILE_DELAY_MS` (default 60 seconds). Both reconciliation scans currently inspect up to 10,000 OpenSearch documents per run; larger production catalogs should move to a paginated reconciliation or transactional outbox. Product search remains on `products-v1`.

## Inventory operations

| Operation | Route |
|---|---|
| Create inventory for a SKU | `POST /inventories` |
| List / get inventory | `GET /inventories`, `GET /inventories/{id}` |
| Read movement history | `GET /inventories/{id}/movements` |
| Adjust on-hand stock | `POST /inventories/{id}/adjustments` |
| Create reservation | `POST /inventory-reservations` |
| List / get reservations | `GET /inventory-reservations`, `GET /inventory-reservations/{id}` |
| Release reservation | `POST /inventory-reservations/{id}/release` |
| Commit reservation | `POST /inventory-reservations/{id}/commit` |

Inventory intentionally has no generic PUT/DELETE. Stock adjustments lock the inventory row, reject on-hand stock below reserved quantity, and append an `ADJUSTMENT` movement. Reservation creation locks the inventory row, checks available stock, and uses a unique idempotency key. The reserve/release/commit paths also execute atomic Redis Lua scripts (`redis/lua/*.lua`) against `product:inventory:{inventoryId}:stock`. The scripts use the PostgreSQL inventory version and locked row values to rebuild missing or stale Redis state; PostgreSQL remains authoritative. Commit consumes both on-hand and reserved quantity; release/expiry only decreases reserved quantity. A scheduled expiry scan runs at `PRODUCT_RESERVATION_EXPIRY_SCAN_MILLIS` (default 30000 ms). Movement rows are append-only and have no update/delete endpoint.

## MongoDB SKU specifications

`sku_specifications` is a MongoDB collection. Its document `_id` is the string form of the PostgreSQL `skus.id` UUID; there is deliberately no cross-database foreign key. `attributes` is a flexible nested JSON object for seller-defined technical attributes. The API validates that the referenced SKU exists in PostgreSQL when creating a document.

## Reviews

| Resource | Collection / nested routes | Item routes |
|---|---|---|
| Review | `GET, POST /reviews` | `GET, PUT, DELETE /reviews/{id}` |
| Review image | `POST /review-images`, `GET /reviews/{reviewId}/images` | `GET, PUT, DELETE /review-images/{id}` |

Review creation always starts in `PENDING`. Public collection listing returns only `APPROVED` reviews. Pending or rejected reviews may be edited/deleted; approved reviews cannot be changed through this CRUD API. Purchase verification against Order Service and moderation/approval endpoints are not implemented yet.

## Domain constraints

- Brand, Category, and Product records start in `PENDING_REVIEW`.
- Seller Listing can only be created for an `APPROVED` Product.
- A seller can have at most one Listing for a given Product.
- Listing content, media, highlights, and SKUs can only be changed while the Listing is `DRAFT` or `REJECTED`.
- SKU price is stored in PostgreSQL `NUMERIC(19,4)`; currency must be three uppercase letters.
- PostgreSQL is authoritative; MongoDB stores flexible SKU attributes; OpenSearch stores derived search projections.

## Not implemented yet

- Category-specific specification templates and validation against category schemas.
- Product/Listing approval and moderation endpoints, authentication/authorization, and verification of customer purchase through Order Service.
- Event-driven seller profile rename propagation from User Service.
- A durable transactional outbox; scheduled full reconciliation is the current recovery mechanism.
