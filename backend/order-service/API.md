# Order Service API

## Checkout and customer operations

`POST /api/v1/orders` requires a customer JWT and an `Idempotency-Key` header. Checkout obtains a live Shipping quote, verifies that it belongs to the authenticated customer and matches the server-derived seller pickup address, customer destination, package and declared value, then reserves Product inventory. Multi-seller carts are split into one order per seller.

- `GET /api/v1/orders?page=0&size=20`: authenticated customer's order history.
- Customer cancellation is available only before carrier pickup and releases or compensates inventory reservations.
- Carrier status events are consumed from Shipping Service and move orders through `IN_TRANSIT`, `DELIVERED`, and `RETURNED`. These states are not manually editable through operations endpoints.

## Seller and Admin operations

All operations endpoints require a JWT. The actor ID is always taken from JWT `sub`; seller IDs in request parameters are used only to select a seller account and are checked against the JWT and User Service membership permissions.

### List orders

- `GET /api/v1/orders/operations?page=0&size=20`: Admin receives full marketplace order snapshots.
- `GET /api/v1/orders/operations?sellerId={sellerId}&page=0&size=20`: Seller receives only that seller's line items and delivery snapshot. The seller ID must exist in JWT `seller_ids` and User Service must grant `order:read`.

### Seller status actions

- `PATCH /api/v1/orders/operations/{orderId}/status` with `{"status":"CONFIRMED"}`: confirms a pending order and commits each inventory reservation.
- Same endpoint with `{"status":"CANCELLED"}`: rejects a pending order or cancels a confirmed order before carrier pickup; active reservations are released and committed reservations are restocked idempotently.
- Requires `ROLE_SELLER`, matching seller ownership, and User Service permission `order:manage`.

### Admin status actions

- `PATCH /api/v1/orders/operations/admin/{orderId}/status` with `{"status":"CONFIRMED"}` or `{"status":"CANCELLED"}`.
- Requires `ROLE_ADMIN`; Admin can confirm pending orders or cancel pending/confirmed orders before carrier pickup.
- Admin actions use the same inventory commit/release/restock workflow as Seller actions. Admin cannot manually set carrier-controlled statuses.

### State rules

| Current state | Seller/Admin action | Result |
|---|---|---|
| PENDING | CONFIRMED | CONFIRMED; commit inventory reservations |
| PENDING | CANCELLED | CANCELLED; release active reservations |
| CONFIRMED | CANCELLED | CANCELLED; restock committed inventory |
| IN_TRANSIT / DELIVERED / RETURNED | Any manual change | Rejected; Shipping owns carrier lifecycle |

The service locks the order row during transition. A transition is emitted through the Order outbox only after inventory operations succeed. The Shipping Service pickup check prevents cancellation after carrier handoff. Order and Shipment states remain separate: shipment carrier webhooks/Kafka events are the source of truth for delivery progress.

## Checkout configuration

Shipping Service staging integration uses GHN. Configure `GHN_BASE_URL`, `GHN_API_TOKEN`, and `GHN_SHOP_ID`. Order Service requires `PRODUCT_INVENTORY_SERVICE_TOKEN`, an internal JWT signed with the shared JWT secret and carrying `ROLE_ORDER_SERVICE` for Product inventory operations. User Service membership checks use the caller's JWT.

## Email notifications

Order Service consumes `order.created.v1`, `order.cancelled.v1`, and `shipment.status.v1` in its email consumer group and sends order and shipment status notifications through configured SMTP.
