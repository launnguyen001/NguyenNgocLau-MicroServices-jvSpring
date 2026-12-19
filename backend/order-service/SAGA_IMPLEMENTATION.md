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

`PROCESSING -> PENDING -> CONFIRMED -> PACKING -> READY -> PICKUP -> IN_TRANSIT -> COMPLETED`

Alternative transitions and ownership:

- `PROCESSING -> FAILED` when checkout reservation fails.
- `PENDING -> FAILED` when a seller rejects its seller order.
- Seller confirms `PENDING -> CONFIRMED`, starts packing with `CONFIRMED -> PACKING`, then marks `PACKING -> READY`.
- Shipping consumes `order.confirmed.v1` to create an `AWAITING_SELLER` handoff record, and consumes `order.ready.v1` to move it to `READY_FOR_HANDOVER`.
- Admin operates the Shipping Service API to update `READY_FOR_HANDOVER -> PICKED_UP -> IN_TRANSIT -> DELIVERED`, or move a pre-terminal state to `CANT_DELIVER`.
- Shipping persists each Admin update and audit payload in the tracking history, then writes `shipment.status.v1` to its Outbox in the same transaction.
- Order consumes shipment status events through its transactional Inbox. `PICKED_UP`, `IN_TRANSIT`, and `DELIVERED` map to `PICKUP`, `IN_TRANSIT`, and `COMPLETED` respectively.
- `CANT_DELIVER` is terminal. Admin cannot retry, reopen, or cancel it.
- When Admin sets `CANT_DELIVER`, Order records a cancellation request and starts a per-order cancellation Saga from the shipment status event. Active reservations are released; committed reservations are restocked by Product. Order updates the terminal status only after Product confirms every release. Failed Product results are retried independently for that seller order.
- The failure reason is stored in `cant_deliver_reasoning` with source `SHIPPING` and responsible party `ADMIN`. Customer can read the history through `GET /api/v1/orders/{orderId}/cant-deliver-reasons`.
- Customer, seller, and Admin order cancellation is handled by a durable per-order cancellation Saga, separate from the master checkout Saga. For `PENDING` orders, it skips Shipping because no shipment exists. For later cancellable orders, it calls Shipping with the internal service token and queues Product release only after Shipping confirms cancellation. The Admin `CANT_DELIVER` action from Shipments enters the same per-order Saga after Shipping has already recorded the delivery failure. Cancelling one seller order does not terminalize the checkout Saga or change the other seller orders' reservation steps.
- GHN is only called by the Shipping quote API. Shipment creation, cancellation, webhook status synchronization, and carrier retry are not part of the active workflow.
- Customer cancellation is blocked after Admin marks `PICKED_UP`.

## Persistence

- `master_orders`: checkout aggregate and financial totals.
- `customer_orders`: one seller-scoped order per seller.
- `saga_instances`: durable checkout orchestration state with optimistic locking.
- `saga_steps`: one inventory reserve/release step per SKU.
- `saga_compensation_logs`: durable release command history.
- `order_cancellation_sagas` and `order_cancellation_saga_steps`: independent cancellation progress and Product release results per seller order.
- `order_outbox`: atomic command/event publication.
- `order_inbox`: duplicate event protection.
- `cant_deliver_reasoning`: auditable source, responsible party, reason, and resolution history.

## Remaining integration work

- Add DDEV end-to-end tests for multi-seller reservation success/failure, late and duplicate events, cancellation races, Admin shipping transitions, terminal `CANT_DELIVER` inventory restock, and failed compensation.
- Add Admin controls for Saga `MANUAL_REVIEW` and recovery of stale reserve/outbox deliveries.
- Run the full Order, Shipping, User, Product and frontend CI suites; verify the local MariaDB/PostgreSQL/Redis/Kafka workflow.
- Validate Admin audit history and the Customer/Seller/Admin screens against realistic test data.

This branch remains in progress. Keep PR #9 Draft until the latest CI and DDEV integration tests pass.
