# Order checkout API

`POST /api/v1/orders` requires a customer JWT and an `Idempotency-Key` header. The request includes the selected carrier and the route/package details required for a live development quote. Order Service requests the GHN or GHTK quote, verifies product/listing state, then creates Product Service inventory reservations. Product Service runs the inventory Lua script atomically before Order Service persists the order.

```json
{
  "addressId": "<customer-address-uuid>",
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
    "fromDistrictId": 1450,
    "fromWardCode": "<GHN ward code>",
    "toDistrictId": 1442,
    "toWardCode": "<GHN ward code>"
  }
}
```

The response contains `subtotal`, `shippingFee`, `shippingProvider`, and `shippingQuoteId`. Configure the GHN/GHTK staging URLs and credentials in the local environment (`GHN_API_TOKEN`, `GHN_SHOP_ID`, `GHTK_API_TOKEN`); the example properties default to the carriers' development endpoints.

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


Checkout security note: Order Service derives the pickup address from the seller's WAREHOUSE/BUSINESS address in User Service, the destination from the authenticated customer's saved address, and declared value from current SKU prices. Client-supplied pickup/destination fields and declaredValueVnd are ignored. The current checkout provider is GHTK; GHN is rejected until seller address records persist carrier district/ward codes. Server-enforced package minimum is 500g per unit and 20×15×10cm; a higher requested weight/dimension may be used for conservative quoting.

## Email notifications

Order Service consumes `order.created.v1`, `order.cancelled.v1`, and `shipment.status.v1` in the `ORDER_EMAIL_GROUP_ID` consumer group and sends confirmation/cancellation/status emails through SMTP. Customers need an email address in the authenticated JWT. Configure the `MAIL_*` values in the local `.env`; the sample values target SMTP on `127.0.0.1:1025` with STARTTLS enabled.
