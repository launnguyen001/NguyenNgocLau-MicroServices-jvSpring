# Product Service API

Base path: `/api/v1`. IDs are UUIDs. Paginated endpoints use Spring Data parameters `page`, `size`, and `sort`. POST returns `201 Created` with a `Location` header, successful PUT returns `200 OK`, and DELETE returns `204 No Content`.

## Catalog and seller listing

| Resource | Collection / nested routes | Item routes |
|---|---|---|
| Brand | `GET, POST /brands` | `GET, PUT, DELETE /brands/{id}` |
| Category | `GET, POST /categories` | `GET, PUT, DELETE /categories/{id}` |
| Product | `GET, POST /products`, seller `POST /products/submissions`, seller `GET /products/submissions/mine`, `GET /products/search?q=...` | `GET, PUT, DELETE /products/{id}`, admin `PATCH /products/{id}/approval`, `PATCH /products/{id}/active` |
| Seller Listing | `GET, POST /listings`, seller `GET /listings/mine` | `GET, PUT, DELETE /listings/{id}`, seller/admin `PATCH /listings/{id}/status` |
| Listing media | `POST /listing-media`, `GET /listings/{listingId}/media` | `GET, PUT, DELETE /listing-media/{id}` |
| Listing highlights | `POST /listing-highlights`, `GET /listings/{listingId}/highlights` | `GET, PUT, DELETE /listing-highlights/{id}` |
| SKU | `POST /skus`, `GET /listings/{listingId}/skus` | `GET, PUT, DELETE /skus/{id}` |
| SKU specifications (MongoDB) | `POST, GET /skus/{skuId}/specifications` | `PUT, DELETE /skus/{skuId}/specifications` |

## Marketplace Listing Search

`GET /api/v1/listings/search` searches the `listings-v1` OpenSearch projection. Supported parameters:

- `q`: full-text query over listing title, product name, brand, category, seller name, description, seller SKU, and indexed SKU attributes. Fuzzy matching uses OpenSearch `AUTO:2,6` (one edit for 2–5 character terms and up to two edits for longer terms).
- `brandId`, `categoryId`, `sellerId`: exact filters.
- `minPrice`, `maxPrice`: price range for the selected currency.
- `currency`: three-letter uppercase currency; defaults to `VND`.
- `sort`: `relevance`, `price_asc`, `price_desc`, `newest`, or `updated`.
- `page`, `size`: zero-based pagination; size defaults to 20 and is capped at 100.

Example: `GET /api/v1/listings/search?q=iphone&brandId={uuid}&minPrice=10000000&maxPrice=30000000&currency=VND&sort=price_asc&page=0&size=20`.

The response contains `items`, `total`, `page`, `size`, and OpenSearch `aggregations` for brands, categories, and sellers. Each item includes its denormalized product, listing, seller identity, SKU, media, and per-currency price range data.

Only listings with `listing_status = APPROVED`, whose Product is approved and active and whose Brand and Category are approved (and active), are indexed. Search applies these visibility filters again.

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
| Commit reservations | Kafka `inventory.commit.command.v1` (one seller-order batch) |

Inventory intentionally has no generic PUT/DELETE. Physical stock is `on_hand_quantity + allocated_quantity + reserved_quantity`: `on_hand` is the normal-sale pool not earmarked for a Flash Sale, `allocated` is stock earmarked for approved Flash Sale lines, and `reserved` is stock held for orders. `availableQuantity` on inventory responses equals `onHandQuantity`; normal orders can never consume `allocated` stock. Stock adjustments lock the inventory row, reject `on_hand + allocated` below zero, and append an `ADJUSTMENT` movement. Reservation creation locks the inventory row (after campaign/line/allocation locks for Flash Sale), checks the target pool, and uses a unique idempotency key. `sourceOrder` (`NORMAL` or `FLASH_SALE`) and `flashSaleLineId` are carried on reservation creation and stored on `inventory_reservations` as local correlation data, so Product resolves the destination pool on release/admin/recovery without reading Order Service.

The reserve/release/commit/allocate/campaign-close paths execute atomic Redis Lua scripts (`redis/lua/*.lua`) against `product:inventory:{inventoryId}:stock` and the Flash Sale allocation hash `product:flash-allocation:{inventoryId}:{lineId}:allocation` (same hash tag). The scripts use the PostgreSQL inventory (and allocation) version and locked row values to rebuild missing or stale Redis state; PostgreSQL remains authoritative. Order reservations have no TTL: they remain ACTIVE while the seller order awaits a business decision. Product changes a reservation only after an explicit commit or release command. **Commit only decreases `reserved` for both NORMAL and FLASH_SALE** — never `on_hand` — because the units already left their source pool at reserve time. Releasing an ACTIVE reservation returns units to `on_hand` for NORMAL or FLASH_SALE after campaign close, and back to `allocated` (plus the line's allocation ledger) for FLASH_SALE while active; releasing a COMMITTED reservation performs the corresponding compensating `RESTOCK`. Seller confirmation sends one Kafka `inventory.commit.command.v1` containing all reservation IDs for that seller order; Product deduplicates by `commandId` in `product_command_inbox`, commits the batch in one PostgreSQL transaction, publishes `inventory.reserve.result.v1` with action `COMMIT`, and echoes the result for `inventory.reserve.command.v1`. Movement rows are append-only, carry an `idempotencyKey`, and have no update/delete endpoint; pool transfers preserve `on_hand_delta + allocated_delta + reserved_delta = 0`, while `COMMIT`/`RESTOCK`/`RECEIPT` record the physical stock change.

## Flash Sale (module `flash_sale`)

Campaign status: `DRAFT -> OPEN -> ACTIVE -> CLOSED`; line status: `PENDING -> APPROVED | REJECTED`, then `CLOSED` when the campaign closes. `CLOSED` is the database status set by a successful close transaction (manual admin call or `FlashSaleCloseScheduler`, default poll 30 s via `app.flash-sale.close-poll-ms`).

| Operation | Route | Access |
|---|---|---|
| Create campaign | `POST /admin/flash-sale/campaigns` | `ROLE_ADMIN` |
| Open registration / activate / close | `POST /admin/flash-sale/campaigns/{id}/open`, `/activate`, `/close` | `ROLE_ADMIN` |
| List campaigns (admin) | `GET /admin/flash-sale/campaigns` | `ROLE_ADMIN` |
| Approve / reject line | `POST /admin/flash-sale/lines/{id}/approve`, `/reject` | `ROLE_ADMIN` |
| Register seller line | `POST /seller/flash-sale/campaigns/{id}/lines` | `ROLE_SELLER` (own SKU) |
| List seller lines | `GET /seller/flash-sale/lines?sellerId={uuid}` | `ROLE_SELLER` (own ID) |
| Public campaigns / lines | `GET /flash-sale/campaigns`, `/flash-sale/campaigns/{id}`, `/flash-sale/campaigns/{id}/lines`, `/flash-sale/lines/{id}` | public |
| Validate line for checkout | `POST /flash-sale/lines/validate` | `ROLE_ORDER_SERVICE`, `ROLE_ADMIN` |

`CreateCampaignRequest`: `{ name, registrationStartAt, registrationEndAt, saleStartAt, saleEndAt }` (ordered ISO-8601 instants). `RegisterLineRequest`: `{ skuId, registeredQuantity, salePrice, currency }`; one pending/approved line per seller + SKU per campaign.

Approving a line immediately earmarks `registeredQuantity` from `inventories.on_hand_quantity` into `inventories.allocated_quantity` and writes `flash_sale_allocations` plus an `ALLOCATE` movement (idempotency key `allocate:{lineId}`). `validate` checks campaign `ACTIVE`, line `APPROVED`, SKU/seller match, and remaining `allocatedQuantity >= quantity`; the authoritative reservation re-checks all of these under row locks in lock order `campaign -> line -> allocation -> inventory`. A Flash Sale reservation consumes `allocated` and the line ledger into `reserved`; closing a campaign reclaims only unreserved `allocated` back to `on_hand` (`CAMPAIGN_CLOSE` movement), leaving `reserved` untouched so later release/restock resolves its pool from the campaign's DB status.

## MongoDB SKU specifications

`sku_specifications` is a MongoDB collection. Its document `_id` is the string form of the PostgreSQL `skus.id` UUID; there is deliberately no cross-database foreign key. `attributes` is a flexible nested JSON object for seller-defined technical attributes. The API validates that the referenced SKU exists in PostgreSQL when creating a document.

## Reviews

| Resource | Collection / nested routes | Item routes |
|---|---|---|
| Review | `GET, POST /reviews` | `GET, PUT, DELETE /reviews/{id}` |
| Review image | `POST /review-images`, `GET /reviews/{reviewId}/images` | `GET, PUT, DELETE /review-images/{id}` |

Review creation always starts in `PENDING`. Public collection listing returns only `APPROVED` reviews. Pending or rejected reviews may be edited/deleted; approved reviews cannot be changed through this CRUD API. Purchase verification against Order Service is not implemented yet, so a successful order is not currently enforced; this remains a required integration before review creation is safe for production.

## Domain constraints

- Brand, Category, and Product records start in `PENDING_REVIEW`. Products also have a separate `active` flag; public product reads require both `APPROVED` and active.
- Category parent must exist; direct self-parenting is rejected.
- Product must reference an existing Brand and Category in this service.
- Seller Listing can only be created for an `APPROVED` Product. Seller ID is an external User Service identifier. Public listing reads expose only approved listings for public products; sellers see only their own listings and admins can see all listings.
- A seller can have at most one Listing for a given Product.
- Listing content, media, highlights, and SKUs can only be changed while the Listing is `DRAFT` or `REJECTED`.
- SKU price is stored in PostgreSQL `NUMERIC(19,4)`; currency must be three uppercase letters.
- PostgreSQL is authoritative; MongoDB stores flexible SKU attributes; OpenSearch stores derived search projections.

## Catalog and listing access

- Anonymous users and customers may browse only products with `approvalStatus=APPROVED` and `active=true`; direct item reads, pagination, and OpenSearch queries use the same rule. Other statuses return `404` on item reads.
- Admins can read all products and use `PATCH /products/{id}/approval` with `{"approvalStatus":"APPROVED"}` (or `REJECTED`, `PENDING_REVIEW`, `DRAFT`) and `PATCH /products/{id}/active` with `{"active":false}`.
- Sellers can submit a proposed catalog template through `POST /products/submissions`; Product Service validates their active seller membership and forces `PENDING_REVIEW`. `GET /products/submissions/mine` shows proposals submitted by the seller's active memberships. The response's `submittedBySellerId` identifies the source; the template is shared catalog data after approval, while seller-specific price, SKU, media, and listing status live on that seller's Listing.
- Public listing reads expose approved listings attached to approved, active products. Sellers get only listings for their active memberships from `GET /listings` or `/listings/mine`; reads of another seller's listing and its SKU/media/highlight/specification data return `404`.
- Sellers may edit only their own draft or rejected listings and their child data; they can submit a draft/rejected listing with `PATCH /listings/{id}/status` and `{"listingStatus":"PENDING_REVIEW"}`. Admins can read/edit all listings and set any allowed listing status through that endpoint.
- User Service login JWTs include active seller membership IDs in `seller_ids`. Product Service also checks membership with User Service before seller reads/writes, so removed memberships are denied even while an older token remains valid. Log in again after a new membership is created to refresh that claim.

## Not implemented yet

- Category-specific specification templates and validation against category schemas.
- Authentication/authorization outside product and listing ownership rules, and verification of customer purchase through Order Service.
- Automatic reconciliation of missed OpenSearch updates after an outage. Product writes index after PostgreSQL commits; failed indexing is logged. The catalog Product search endpoint (`/api/v1/products/search`) still returns `503` while OpenSearch is unavailable; marketplace Listing search has the PostgreSQL fallback documented below.

## Service boundaries

PostgreSQL is authoritative for catalog, listings, SKU price, and inventory. Seller, customer, order, and admin user IDs are external identifiers; this service does not create cross-service foreign keys. MongoDB stores flexible SKU attributes keyed by the PostgreSQL SKU ID. OpenSearch is a derived product search index, never the source of truth. Product writes update the index after PostgreSQL commits. `GET /api/v1/products/search?q=...` searches `name`, `slug`, and `description` with `AUTO:2,6` fuzzy matching (default page size 20, maximum 100); non-admin search is filtered to approved, active products. Set `OPENSEARCH_URI` to the endpoint and optionally `OPENSEARCH_PRODUCT_INDEX` (default `products-v1`).

### Search availability and PostgreSQL fallback

`GET /api/v1/listings/search` uses OpenSearch as its primary provider. Connection failures, timeouts, HTTP 404 (missing index), HTTP 5xx responses, and HTTP 408/429 responses trigger a PostgreSQL fallback.

The fallback preserves public visibility rules, Brand/Category/Seller filters, currency-aware price filters, sorting, pagination, response item shape, and Brand/Category/Seller aggregation buckets. It uses PostgreSQL `ILIKE`, so fuzzy matching, OpenSearch relevance scoring, and MongoDB SKU-attribute search are unavailable during fallback. Relevance sorting is approximated by exact/prefix title and product-name matches followed by update time.

The response includes `searchMode` (`OPENSEARCH` or `DATABASE_FALLBACK`) and `degraded`. If PostgreSQL also fails, the endpoint returns HTTP 503.

OpenSearch connect/read timeouts are configurable with `OPENSEARCH_CONNECT_TIMEOUT_MS` (default 500 ms) and `OPENSEARCH_READ_TIMEOUT_MS` (default 2000 ms). After an availability failure, a small in-process circuit breaker skips OpenSearch for `OPENSEARCH_CIRCUIT_OPEN_MS` (default 10000 ms); one request probes OpenSearch when the interval expires. PostgreSQL remains authoritative; fallback results are read directly from PostgreSQL.

## Admin moderation queue

Admin-only moderation endpoints (ROLE_ADMIN):

- GET /api/v1/admin/moderation/pending-counts returns exact pending totals for brands, categories, products, listings, and reviews.
- GET /api/v1/admin/moderation/brands?status=PENDING_REVIEW&page=0&size=20
- GET /api/v1/admin/moderation/categories?status=PENDING_REVIEW&page=0&size=20
- GET /api/v1/admin/moderation/reviews?status=PENDING&page=0&size=20
- PATCH /api/v1/admin/moderation/{brands|categories|products|listings}/{id} with { "status": "APPROVED" }, { "status": "REJECTED", "reason": "..." }, or { "status": "SUSPENDED", "reason": "..." } when currently approved.
- A seller may edit and resubmit their rejected or suspended brand/category/product/listing submission. Suspending an approved record removes it from public catalog/search until it is approved again.

Moderation records the authenticated admin subject and timestamp. Rejection requires a reason. SKU and inventory remain separate operational aggregates.
