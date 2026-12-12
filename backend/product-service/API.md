# Product Service API

Base path: `/api/v1`. IDs are UUIDs. Paginated endpoints use Spring Data parameters `page`, `size`, and `sort`. POST returns `201 Created` with a `Location` header, successful PUT returns `200 OK`, and DELETE returns `204 No Content`.

## Catalog and seller listing

| Resource | Collection / nested routes | Item routes |
|---|---|---|
| Brand | `GET, POST /brands` | `GET, PUT, DELETE /brands/{id}` |
| Category | `GET, POST /categories` | `GET, PUT, DELETE /categories/{id}` |
| Product | `GET, POST /products`, `GET /products/search?q=...` | `GET, PUT, DELETE /products/{id}` |
| Seller Listing | `GET, POST /listings` | `GET, PUT, DELETE /listings/{id}` |
| Listing media | `POST /listing-media`, `GET /listings/{listingId}/media` | `GET, PUT, DELETE /listing-media/{id}` |
| Listing highlights | `POST /listing-highlights`, `GET /listings/{listingId}/highlights` | `GET, PUT, DELETE /listing-highlights/{id}` |
| SKU | `POST /skus`, `GET /listings/{listingId}/skus` | `GET, PUT, DELETE /skus/{id}` |
| SKU specifications (MongoDB) | `POST, GET /skus/{skuId}/specifications` | `PUT, DELETE /skus/{skuId}/specifications` |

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

`sku_specifications` is a MongoDB collection. Its document `_id` is the string form of the PostgreSQL `skus.id` UUID; there is deliberately no cross-database foreign key. `attributes` is a flexible nested JSON object for seller-defined technical attributes (for example `color`, `size`, `material`, or `cpu`, `ram`, `storage`). `schemaVersion` identifies the attribute contract version. The API validates that the referenced SKU exists in PostgreSQL when creating a document.

Example document:

```json
{
  "_id": "<sku-uuid>",
  "attributes": { "color": "Black", "ramGb": 16, "storageGb": 512 },
  "schemaVersion": "1",
  "createdAt": "2026-12-05T00:00:00Z",
  "updatedAt": "2026-12-05T00:00:00Z"
}
```

MongoDB document writes are atomic per document, but are not part of a PostgreSQL transaction. SKU deletion and cross-store orphan cleanup must therefore be handled as an explicit lifecycle/reconciliation workflow.

## Reviews

| Resource | Collection / nested routes | Item routes |
|---|---|---|
| Review | `GET, POST /reviews` | `GET, PUT, DELETE /reviews/{id}` |
| Review image | `POST /review-images`, `GET /reviews/{reviewId}/images` | `GET, PUT, DELETE /review-images/{id}` |

Review creation always starts in `PENDING`. Public collection listing returns only `APPROVED` reviews. Pending or rejected reviews may be edited/deleted; approved reviews cannot be changed through this CRUD API. Purchase verification against Order Service and moderation/approval endpoints are not implemented yet. Customer and order IDs are external identifiers.

## Domain constraints

- Brand, Category, and Product records start in `PENDING_REVIEW`.
- Category parent must exist; direct self-parenting is rejected.
- Product must reference an existing Brand and Category in this service.
- Seller Listing can only be created for an `APPROVED` Product. Seller ID is an external User Service identifier.
- A seller can have at most one Listing for a given Product.
- Listing content, media, highlights, and SKUs can only be changed while the Listing is `DRAFT` or `REJECTED`.
- Listing media supports `IMAGE` and `VIDEO`; a partial unique index enforces at most one primary media item per Listing.
- SKU price is stored in PostgreSQL as `NUMERIC(19,4)`; currency must be three uppercase letters.
- Validation failures return `400`, missing resources return `404`, and database constraint conflicts return `409`. DTOs are used at API boundaries; JPA entities are not returned directly.

## Not implemented yet

- Category-specific specification templates and validation against category schemas.
- Product/Listing approval and moderation endpoints, authentication/authorization, and verification of customer purchase through Order Service.
- Automatic reconciliation of missed OpenSearch updates after an outage. Product writes index after PostgreSQL commits; failed indexing is logged, and search returns `503` while OpenSearch is unavailable.

## Service boundaries

PostgreSQL is authoritative for catalog, listings, SKU price, and inventory. Seller, customer, order, and admin user IDs are external identifiers; this service does not create cross-service foreign keys. MongoDB stores flexible SKU attributes keyed by the PostgreSQL SKU ID. OpenSearch is a derived product search index, never the source of truth. Product create/update/delete operations update the index after the PostgreSQL transaction commits. Search uses `name`, `slug`, and `description` through `GET /api/v1/products/search?q=...` (default page size 20, maximum 100). Set `OPENSEARCH_URI` to the endpoint and optionally `OPENSEARCH_PRODUCT_INDEX` (default `products-v1`).
