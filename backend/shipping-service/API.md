# Shipping Service API

Base path: /api/v1. The service stores shipping quotes, creates seller-specific shipments from OrderCreated events, and consumes authenticated GHN webhook updates.

## Customer checkout

- POST /shipping/quotes creates a live GHN quote for the authenticated customer and persists a short-lived quote snapshot. For GHN, Shipping Service uses the configured GHN environment and resolves current province/ward IDs from the new two-level address catalogue.
- GET /shipping/quotes/{quoteId} returns the unexpired quote and its request snapshot to the customer who created it. Order Service uses this to verify the checkout against the exact quote before saving an order.
- GET /shipments/orders/{orderId}/picked-up returns whether a shipment has been picked up. This check is used by Order Service to prevent cancellation after carrier handoff.

## Seller and Admin operations

- GET /shipments/operations requires ROLE_SELLER or ROLE_ADMIN.
- Admin receives all shipments. Seller receives shipments only for seller IDs in the JWT seller_ids claim.
- Response includes shipment ID, order ID, seller ID, provider, quote ID, fee, status, and timestamps.
- PATCH /shipments/operations/{shipmentId}/status updates one shipment's delivery status as an Admin. Use the shipment ID from the operations response because one order can have multiple seller shipments.

## Carrier webhooks

- POST /shipping/webhooks/ghn requires X-Webhook-Secret.
- Accepted carrier updates move shipment status through PICKED_UP, IN_TRANSIT, DELIVERED, RETURNED, or CANCELLED. Status changes are persisted to shipment_tracking_events and shipping_outbox; Order Service consumes shipment status events to update the customer order.

Carrier webhook secrets must be configured independently from API JWT secrets. Do not expose webhook endpoints to the browser.
