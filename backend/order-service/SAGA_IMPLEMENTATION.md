# Checkout Saga implementation

## Checkout boundary

- `master_orders` represents one customer checkout across multiple sellers.
- Existing `customer_orders` rows are seller-scoped orders linked by `master_order_id`.
- One master checkout creates exactly one seller order per seller.
- Seller orders use independent status lifecycles after the master checkout is accepted.
- Checkout is idempotent by customer + `Idempotency-Key`.

## New asynchronous API

- `POST /api/v1/checkouts` accepts one delivery address, cart lines, and one shipping quote per seller.
- `GET /api/v1/checkouts/{masterOrderId}` returns aggregate status, subtotal, shipping total, grand total, and seller-order summaries.
- `POST /api/v1/checkouts/{masterOrderId}/cancel` cancels the entire checkout only while inventory reservation is still processing.
- After checkout reaches `PENDING`, seller orders are independent; the customer cancels a specific seller order through the existing order cancellation endpoint.

Request shape:

```json
{
  "addressId": "customer-address-uuid",
  "items": [
    { "skuId": "sku-uuid-a", "quantity": 2 },
    { "skuId": "sku-uuid-b", "quantity": 1 }
  ],
  "sellerShippingQuotes": [
    { "sellerId": "seller-uuid-a", "shippingQuoteId": "quote-uuid-a" },
    { "sellerId": "seller-uuid-b", "shippingQuoteId": "quote-uuid-b" }
  ]
}
```

Each seller quote is checked against the seller warehouse, destination snapshot, provider, expiry, declared value, and minimum parcel weight. A seller order cannot combine SKUs from different warehouses.

## Inventory reservation Saga

1. Order Service validates cart/catalog/address and each seller shipping quote.
2. In one Order DB transaction it persists the master order, seller orders in `PROCESSING`, Saga instance, reservation steps, and one reserve command per SKU in the Order Outbox.
3. Order Outbox publishes `inventory.reserve.command.v1`.
4. Product Service consumes the command and calls the existing `InventoryReservationService`; Redis Lua + PostgreSQL remain owned by Product Service.
5. Product Service publishes success/failure through its Product Outbox to `inventory.reserve.result.v1`.
6. Order Service consumes results through the transactional Inbox. When every reservation succeeds, the master and all seller orders transition to `PENDING`.
7. If any reservation fails, the Saga enters compensation and emits release commands for every successful reservation. Late successful reserve results during compensation are also released.
8. The checkout becomes `FAILED` after all outstanding reserve/release commands settle. A failed release leaves the Saga in `COMPENSATION_FAILED` for operational recovery.
9. Customer cancellation during `PROCESSING` moves the Saga to compensation and releases any successful or late-arriving reservations.

## Seller order lifecycle

`PROCESSING -> PENDING -> CONFIRMED -> PACKING -> READY -> PICKUP -> COMPLETED`

Alternative transitions:

- `PROCESSING -> FAILED` when checkout reservation fails.
- `PENDING -> FAILED` when a seller rejects its seller order.
- `CONFIRMED/PACKING/READY -> CANT_DELIVER` when shipment creation or fulfilment cannot proceed.
- `CANT_DELIVER -> PACKING` when a retry successfully creates the shipment.
- `PICKUP -> RETURN` when the carrier reports delivery failure and return handling begins.
- Customer and seller cancellation is allowed before `PICKUP`; Order calls Shipping with the shared internal service token and commits cancellation only after GHN accepts carrier cancellation (or when no carrier shipment exists).
- Seller marks `PACKING -> READY` after packing; carrier pickup may authoritatively overtake a delayed `READY` event and advance `PACKING -> PICKUP`.
- Delivery failure reasons are resolved when a retry reaches `PACKING`, the order is cancelled, or GHN confirms the parcel has returned to the seller.
- Shipping consumes `order.confirmed.v1`, snapshots the selected seller pickup address ID, and obtains private sender contact details from User Service over the internal-token endpoint.
- GHN create success maps `CONFIRMED -> PACKING`; GHN create rejection maps to `CANT_DELIVER` and records source, responsible party, code, and description in `cant_deliver_reasoning`.
- Customer can read failure history through `GET /api/v1/orders/{orderId}/cant-deliver-reasons`.
- GHN cancellation is requested synchronously before Order commits customer cancellation. A Shipping cancellation tombstone prevents a delayed confirmation event from creating a shipment after cancellation.
- Transient GHN create failures remain `CREATE_PENDING` and retry with the same local shipment UUID as GHN `client_order_code`; permanent carrier rejection becomes `CREATE_FAILED`.
- Shipment creation maps to `PACKING`; Order reaches `PICKUP` only from GHN's explicit `picked` callback or a later GHN state (delivery/return) that proves the parcel has already been picked up. Intermediate `IN_TRANSIT` callbacks alone do not advance Order to `PICKUP`.
- GHN `delivery_fail` and return lifecycle callbacks map to `RETURN`; the carrier failure reason is also appended to `cant_deliver_reasoning`.
- GHN webhooks are authenticated with the configured custom `X-Webhook-Secret` header and deduplicated by `OrderCode + Type + Time`; out-of-order delivery milestones are synthesized only when later GHN states prove those milestones occurred.
- Customer cancellation is blocked after pickup.

## Persistence

- `master_orders`: checkout aggregate and financial totals.
- `customer_orders`: one seller-scoped order per seller.
- `saga_instances`: durable checkout orchestration state with optimistic locking.
- `saga_steps`: one inventory reserve/release step per SKU.
- `saga_compensation_logs`: durable release command history.
- `order_outbox`: atomic command/event publication.
- `order_inbox`: duplicate event protection.
- `cant_deliver_reasoning`: auditable source, responsible party, reason, and resolution history.

## Remaining integration work

- Frontend checkout must request one GHN quote per seller and switch from `POST /api/v1/orders` to `POST /api/v1/checkouts`.
- Shipping now consumes `order.confirmed.v1` (not `order.created.v1`) and creates an idempotent internal shipment hand-off record only after seller confirmation. It does **not** yet call GHN's create-shipment API, and `READY_FOR_CARRIER` must not be treated as carrier acceptance or used to transition the order to `PACKING`.
- Complete GHN create-shipment command/result handling. The current seller pickup response intentionally omits private `contact_name` and `contact_phone_e164`; Shipping needs a service-authenticated way to obtain and snapshot these fields (plus the selected warehouse address ID) without exposing seller contact data to customer checkout. On GHN acceptance, publish a shipment-created result so Order transitions `CONFIRMED -> PACKING`; on rejection, persist `cant_deliver_reasoning` and transition to `CANT_DELIVER`.
- Keep `IN_TRANSIT` distinct from `PICKUP`: Order now enters `PICKUP` only on GHN's explicit `PICKED_UP` callback.
- Add retry/recovery worker for `COMPENSATION_FAILED` and stale Saga steps.
- Add integration tests for multi-seller success, one-seller reservation failure, late results, duplicate/out-of-order events, cancellation, and failed compensation.
- Run Maven build and DDEV MariaDB/PostgreSQL/Redis/Kafka integration tests before merging.

This branch is an in-progress implementation. Do not treat it as production-ready until the remaining integration tests and operational recovery are complete.
