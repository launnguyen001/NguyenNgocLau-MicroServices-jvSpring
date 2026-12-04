# Product Service CRUD API

Base path: `/api/v1`. IDs are UUIDs unless the Mongo document endpoint explicitly uses a string ID. POST returns `201 Created` and a `Location` header; successful PUT returns `200`; DELETE returns `204`. Missing resources return `404`, validation failures return `400`, and unique/FK conflicts return `409`.

## PostgreSQL resources

| Resource | Collection routes | Item routes | Fields |
|---|---|---|---|
| Brand | `GET, POST /brands` | `GET, PUT, DELETE /brands/{id}` | `name`, `slug`, `description`, `active` |
| Category | `GET, POST /categories` | `GET, PUT, DELETE /categories/{id}` | `name`, `slug`, `description`, `parentCategoryId`, `active` |
| Product | `GET, POST /products` | `GET, PUT, DELETE /products/{id}` | `name`, `slug`, `description`, `brandId`, `categoryId`, `status` |
| Product image | `GET, POST /product-images` | `GET, PUT, DELETE /product-images/{id}` | `productId`, `imageUrl`, `altText`, `sortOrder`, `primary` |
| Product listing | `GET, POST /listings` | `GET, PUT, DELETE /listings/{id}` | `productId`, external `sellerId`, `sku`, `price`, `currency`, `status` |
| Inventory | `GET, POST /inventories` | `GET, PUT, DELETE /inventories/{id}` | `listingId`, `availableQuantity`, `reservedQuantity` |
| Review | `GET, POST /reviews` | `GET, PUT, DELETE /reviews/{id}` | `productId`, optional `listingId`, external `customerId`/`orderId`, `rating`, `title`, `body`, `status` |
| Review image | `GET, POST /review-images` | `GET, PUT, DELETE /review-images/{id}` | `reviewId`, `imageUrl`, `sortOrder` |

Product listing queries can filter by `brandId`/`categoryId`; listings can filter by `productId`/`sellerId`; reviews can filter by `productId`/`customerId`. Product and listing references are checked within this service. Seller, customer, and order IDs remain external IDs and have no cross-service foreign keys.

## MongoDB resources

- `GET, PUT, DELETE /products/{productId}/specification`: read, upsert, or delete the flexible specification document in Product's logical database. PUT creates or replaces the document; the document ID is the product UUID.
- `GET, POST /specification-templates`, `GET, PUT, DELETE /specification-templates/{id}`: manage category-specific flexible templates in the same Product database. `categoryId` references this service's Category by ID.

Chat data is not stored in either collection. Chat continues to use its separate `chat` logical database.

## Inventory lifecycle

- `GET /inventories/{inventoryId}/movements` and `GET /inventory-movements/{id}` read the append-only movement history.
- `POST /inventories/{inventoryId}/movements` applies a manual available-stock adjustment (`availableDelta`, `reason`, optional `referenceId`).
- `GET, POST /inventory-reservations` lists reservations (optional `listingId`) or reserves stock with `listingId`, external `orderId`, positive `quantity`, unique `idempotencyKey`, and future `expiresAt`.
- `POST /inventory-reservations/{id}/release` releases held quantity; `POST /inventory-reservations/{id}/commit` consumes the held quantity.
- Held reservations expire automatically, using `PRODUCT_RESERVATION_EXPIRY_SCAN_MILLIS` (default `30000`). A repeated idempotency key with the same listing/order/quantity returns the original reservation.
- Movement records cannot be updated or deleted. Inventory cannot be removed once it has reservation or movement history.

## Schema and behavior notes

The PostgreSQL tables are created by the reviewed Flyway migration `src/main/resources/db/migration/V1__product_catalog.sql`; Hibernate remains in `validate` mode. Foreign keys exist only between Product-owned tables. Seller, customer, and order identifiers are not foreign keys.

Review creation always starts in `PENDING`; updating a review cannot approve it. Purchase verification and moderation require an Order contract and authorization policy. Inventory operations lock the inventory row and record stock deltas as movements. Authentication/authorization is not added by this CRUD layer.
