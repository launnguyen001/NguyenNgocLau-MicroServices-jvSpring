# Order checkout API

`POST /api/v1/orders` requires a customer JWT and an `Idempotency-Key` header. Checkout first requests a live quote from Shipping Service, then includes its `shippingQuoteId` when placing the order. Order Service verifies that the quote belongs to the authenticated customer, is unexpired, and exactly matches the server-derived pickup, destination, package, and declared value before persisting the order. It verifies product/listing state and creates Product Service inventory reservations through the checkout Saga. A successful reservation is a durable business hold; it has no TTL and remains reserved until an explicit seller confirmation commit or a valid cancellation/release.

```json
{
  "addressId": "<customer-address-uuid>",
  "shippingQuoteId": "<shipping-quote-uuid>",
  "items": [{ "skuId": "<sku-uuid>", "quantity": 2 }],
  "shipping": {
    "provider": "GHN",
    "pickupProvince": "Hồ Chí Minh",
    "pickupDistrict": "Quận 1",
    "pickupWard": "Phường Bến Nghé",
    "pickupAddress": "<sender address>",
    "destinationProvince": "Hà Nội",
    "destinationDistrict": "Quận Hoàn Kiếm",
    "destinationWard": "Phường Hàng Bạc",
    "destinationAddress": "<recipient address>",
    "weightGrams": 800,
    "declaredValueVnd": 250000,
    "lengthCm": 20,
    "widthCm": 15,
    "heightCm": 10,
    "fromDistrictId": null,
    "fromWardCode": null,
    "toDistrictId": null,
    "toWardCode": null
  }
}
```

The response contains `subtotal`, `shippingFee`, `shippingProvider`, and `shippingQuoteId`. Checkout currently uses GHN staging. Configure `GHN_BASE_URL=https://dev-online-gateway.ghn.vn`, `GHN_API_TOKEN`, and `GHN_SHOP_ID` in the Shipping Service environment. Shipping Service resolves province and ward names through GHN's new two-level master-data API and requests a quote using the matching GHN ward IDs. GHN staging requires a staging account and its own token/shop ID. Order Service also needs `PRODUCT_INVENTORY_SERVICE_TOKEN`, an internal JWT signed with the shared JWT secret and carrying only `ROLE_ORDER_SERVICE` for Product Service inventory operations.

## Customer order history and cancellation

- `GET /api/v1/orders?page=0&size=20` returns the authenticated customer's orders.
- Customers can request cancellation while an order is `PENDING`, `CONFIRMED`, `PACKING`, or `READY`, before carrier pickup.
- Order cancellation is asynchronous and handled by a per-order Saga, separate from the checkout Saga. A `PENDING` order has no shipment, so its Saga skips Shipping and publishes Product release commands. For a later order, it first asks Shipping to cancel the shipment; only after Shipping confirms does it publish Product release commands. Order commits the terminal status after every Product release result succeeds.
- GHN webhook updates move the order through `IN_TRANSIT`, `DELIVERED`, and `RETURNED` via the shipment status Kafka event.

## Seller and Admin order operations

Checkout splits a multi-seller cart into one Order per seller because a single carrier quote and pickup origin cannot safely represent multiple seller warehouses. Each order must contain items from exactly one seller.

### List orders

- `GET /api/v1/orders/operations?page=0&size=20` is available to Seller and Admin.
- Admin receives full order snapshots across the marketplace.
- Seller must provide `sellerId` as a selected shop context: `GET /api/v1/orders/operations?sellerId={sellerId}&page=0&size=20`.
- Seller receives only line items belonging to that seller, plus the delivery snapshot needed for fulfillment. The seller ID must be present in the authenticated JWT `seller_ids` claim and User Service must grant `order:read`. Seller IDs are never accepted as proof of actor identity.

### Seller status actions

- `PATCH /api/v1/orders/operations/{orderId}/status` with `{"status":"CONFIRMED"}` starts an asynchronous Seller Confirmation Saga. The API returns HTTP `202 Accepted` while the order remains `PENDING`; Order publishes `inventory.commit.command.v1`, Product commits all reservations for that seller order atomically and replies on `inventory.reserve.result.v1` with action `COMMIT`. Order changes the status to `CONFIRMED` only after consuming a successful result.
- The same endpoint with `{"status":"CANT_DELIVER"}` requests cancellation for a `PENDING`, `CONFIRMED`, `PACKING`, or `READY` order. The Saga coordinates Shipping and Product before changing the final Order status.
- Requires `ROLE_SELLER`, matching seller ownership, and User Service permission `order:manage`. The actor user ID is read from JWT `sub`; the selected seller ID is checked against the token and membership permission.

### Admin status actions

- `PATCH /api/v1/orders/operations/admin/{orderId}/status` with `{"status":"CONFIRMED"}` starts the same asynchronous Seller Confirmation Saga and returns HTTP `202 Accepted`.
- The same endpoint with `{"status":"CANT_DELIVER"}` requests cancellation for a pending, confirmed, packing, or ready order. The Saga coordinates Shipping and Product before changing the final Order status.
- Requires `ROLE_ADMIN`. Admin actions use the same asynchronous inventory commit/release/restock workflow as Seller actions.

### State transition rules

| Current state | Requested status | Result |
|---|---|---|
| PENDING | CONFIRMED | Confirmation Saga starts; order remains PENDING until Product commit result succeeds |
| PENDING | CANCELLED / CANT_DELIVER | Saga releases active reservations; Order updates after Product confirms |
| CONFIRMED / PACKING / READY | CANCELLED / CANT_DELIVER | Saga cancels shipment, then Product releases/restocks; Order updates after Product confirms |
| IN_TRANSIT / DELIVERED / RETURNED | Any manual status | Rejected; Shipping Service owns carrier lifecycle |

The order row is locked while the confirmation/cancellation request and outbox event are written. A confirmation command includes the complete reservation set for one seller order, so Product either commits the whole set or rejects it; it does not partially confirm a multi-SKU order. The Order cancellation Saga asks Shipping to cancel eligible shipments, then sends Product release commands and waits for their results before committing the final status. Shipment status changes to `CANT_DELIVER` also enter this Saga through the shipment status consumer; Order no longer releases inventory synchronously while consuming that event.

## Checkout security note

Order Service derives the pickup address from the seller's WAREHOUSE/BUSINESS address in User Service, the destination from the authenticated customer's saved address, and declared value from current SKU prices. Client-supplied pickup/destination fields and `declaredValueVnd` are ignored. GHN staging uses the current two-level address model; historical district text remains part of the stored address for display but is not sent as a GHN district code. Server-enforced package minimum is 500g per unit and 20×15×10cm; a higher requested weight/dimension may be used for conservative quoting.

## Email notifications

Order Service consumes `order.created.v1`, `order.cancelled.v1`, and `shipment.status.v1` in the `ORDER_EMAIL_GROUP_ID` consumer group and sends confirmation/cancellation/status emails through SMTP. Customers need an email address in the authenticated JWT. Configure the `MAIL_*` values in the local `.env`; the sample values target SMTP on `127.0.0.1:1025` with STARTTLS enabled.
