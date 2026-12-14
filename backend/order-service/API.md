# Order checkout API

`POST /api/v1/orders` requires a customer JWT and an `Idempotency-Key` header. Checkout first requests a live quote from Shipping Service, then includes its `shippingQuoteId` when placing the order. Order Service verifies that the quote belongs to the authenticated customer, is unexpired, and exactly matches the server-derived pickup, destination, package, and declared value before persisting the order. It verifies product/listing state and creates Product Service inventory reservations as part of checkout.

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

Customers can cancel only while an order is `PENDING` or `CONFIRMED`. Cancellation also checks Shipping Service for carrier pickup and releases pending inventory reservations. GHN/GHTK webhook updates move the order through `IN_TRANSIT`, `DELIVERED`, and `RETURNED` via the shipment status Kafka event.


## Customer order history and operations views

- GET /api/v1/orders?page=0&size=20 returns the authenticated customer's orders.
- GET /api/v1/orders/operations?page=0&size=20 is available to Seller and Admin. Admin receives full order snapshots; Seller receives only line items associated with seller IDs embedded in the authenticated JWT, with the delivery snapshot required for fulfillment. Seller IDs are never accepted from query parameters.

Seller operations are currently read-only. Per-seller fulfillment state transitions are a separate required change because one customer order can contain items from multiple sellers; a global order status must not be changed by one seller acting on the entire order.


## Seller fulfillment actions

- GET /api/v1/orders/operations?sellerId={sellerId}&page=0&size=20 lists only line items belonging to the selected seller. The seller ID must be present in the authenticated JWT seller_ids claim.
- PATCH /api/v1/orders/operations/{orderId}/status with { "status": "CONFIRMED" } commits each inventory reservation and confirms the order.
- PATCH /api/v1/orders/operations/{orderId}/status with { "status": "CANCELLED" } rejects a PENDING order and releases active reservations (or restocks reservations already committed during a retried confirmation).

An order is restricted to one seller. The checkout UI splits a multi-seller cart into one order per seller because a single carrier quote and pickup origin cannot safely represent multiple seller warehouses. Seller actions also re-check the seller membership against User Service; seller IDs from request bodies are never trusted. Customer cancellation inspects each reservation's actual state, so a partially completed confirmation can be compensated safely.


Checkout security note: Order Service derives the pickup address from the seller's WAREHOUSE/BUSINESS address in User Service, the destination from the authenticated customer's saved address, and declared value from current SKU prices. Client-supplied pickup/destination fields and declaredValueVnd are ignored. GHN staging uses the current two-level address model; historical district text remains part of the stored address for display but is not sent as a GHN district code. Server-enforced package minimum is 500g per unit and 20×15×10cm; a higher requested weight/dimension may be used for conservative quoting.

## Email notifications

Order Service consumes `order.created.v1`, `order.cancelled.v1`, and `shipment.status.v1` in the `ORDER_EMAIL_GROUP_ID` consumer group and sends confirmation/cancellation/status emails through SMTP. Customers need an email address in the authenticated JWT. Configure the `MAIL_*` values in the local `.env`; the sample values target SMTP on `127.0.0.1:1025` with STARTTLS enabled.
