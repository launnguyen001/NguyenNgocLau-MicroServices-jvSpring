# Shipping Service API

Base path: /api/v1. The service stores shipping quotes, creates seller-specific shipments from OrderCreated events, and consumes authenticated GHN/GHTK webhook updates.

## Customer checkout

- POST /shipping/quotes creates a live GHN or GHTK quote and persists a short-lived quote snapshot.
- GET /shipments/orders/{orderId}/picked-up returns whether a shipment has been picked up. This check is used by Order Service to prevent cancellation after carrier handoff.

## Seller and Admin operations

- GET /shipments/operations requires ROLE_SELLER or ROLE_ADMIN.
- Admin receives all shipments. Seller receives shipments only for seller IDs in the JWT seller_ids claim.
- Response includes shipment ID, order ID, seller ID, provider, quote ID, fee, status, and timestamps.

## Carrier webhooks

- POST /shipping/webhooks/ghn requires X-Webhook-Secret.
- POST /shipping/webhooks/ghtk requires hash and partner_id/status_id query parameters.
- Accepted carrier updates move shipment status through PICKED_UP, IN_TRANSIT, DELIVERED, RETURNED, or CANCELLED. Status changes are persisted to shipment_tracking_events and shipping_outbox; Order Service consumes shipment status events to update the customer order.

Carrier webhook secrets must be configured independently from API JWT secrets. Do not expose webhook endpoints to the browser.
