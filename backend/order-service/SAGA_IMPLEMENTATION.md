# Checkout Saga implementation

## Domain boundary

- `master_orders` represents one customer checkout across all sellers.
- Existing `customer_orders` rows become seller-scoped orders and receive a nullable `master_order_id` during the compatibility period.
- Checkout Saga belongs to Order Service and coordinates inventory reservation across every seller order.
- Seller order lifecycles are independent after the master checkout is committed.

## Seller order lifecycle

`PROCESSING -> PENDING -> CONFIRMED -> PACKING -> READY -> PICKUP -> COMPLETED`

Alternative transitions:

- `PROCESSING -> FAILED` when checkout cannot reserve all requested inventory.
- `PENDING -> FAILED` when a seller rejects its seller order.
- `CONFIRMED/PACKING/READY -> CANT_DELIVER` when shipment creation or fulfilment cannot proceed.
- `CANT_DELIVER -> PACKING` when a retry successfully creates the shipment.
- `PICKUP -> RETURN` when the carrier reports delivery failure and return handling begins.
- Customer cancellation is allowed before `PICKUP`, subject to reservation/shipment coordination.
- `PICKUP`, `COMPLETED`, `RETURN`, `FAILED`, and `CANCELLED` do not permit ordinary customer cancellation.

Shipment creation and carrier pickup are different facts: `ShipmentCreated` maps to `PACKING`; only `ShipmentPickupSucceeded` maps to `PICKUP`.

## Saga persistence

- `saga_instances`: one durable checkout orchestration instance per master order.
- `saga_steps`: one inventory action per SKU reservation/release, including seller-order ownership and command idempotency.
- `saga_compensation_logs`: appendable operational history for release attempts.
- `version` on Saga instance provides optimistic concurrency protection.

## Implementation sequence

This branch begins with the persistence and lifecycle foundation. The next implementation slices must wire checkout creation to master/seller order persistence, publish reserve commands through Order Outbox, consume Product reservation results through an idempotent Inbox, and run compensation/recovery. Shipping command/response integration follows after seller confirmation. Do not treat this foundation commit as a completed end-to-end Saga until those consumers and integration tests are present.
