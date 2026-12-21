# Chat Service: Chat + Notification

## Responsibilities

chat-service owns two independent modules:

- **Chat**: private/group conversations, message history, typing events, read states and WebSocket presence.
- **Notification**: Kafka event consumers, recipient resolution, durable in-app notification history, unread state and realtime delivery.

They share the same Spring Boot process and MongoDB instance, but do not share collections or domain models.

## Local configuration

Configure these values in backend/chat-service/.env and use the same internal token/JWT secret in User Service:

| Variable | Local value |
|---|---|
| CHAT_SERVICE_SERVER_PORT | 8086 |
| CHAT_MONGODB_URI | mongodb://127.0.0.1:27018/chat |
| CHAT_MONGODB_DATABASE | chat |
| USER_SERVICE_BASE_URL | http://127.0.0.1:8082 |
| JWT_SECRET_BASE64 | Same signing secret as User Service |
| INTERNAL_SERVICE_TOKEN | Same random token as User Service |
| KAFKA_BOOTSTRAP_SERVERS | 127.0.0.1:9094 |

Frontend:

- CHAT_SERVICE_URL=http://127.0.0.1:8086
- NEXT_PUBLIC_CHAT_WS_URL=ws://127.0.0.1:8086/ws

The internal token is service-to-service authentication for User Directory endpoints. Do not commit its real value.

## Chat collections

- chat_rooms: direct/group conversation metadata and participants.
- chat_messages: messages.
- chat_read_states: last-read cursor by conversation and user.

Direct conversations use a unique, sorted participant key to avoid duplicate 1:1 rooms.

## Notification collections

- notifications: durable notification history.
- notification_preferences: in-app preference and muted notification types.

A unique compound index on eventId + recipientId makes delivery idempotent. Notifications are persisted before WebSocket push, so offline users can read them later.

## REST API

### Chat

- POST /api/v1/chat/conversations/direct
- POST /api/v1/chat/conversations/group
- GET /api/v1/chat/conversations
- GET /api/v1/chat/conversations/{roomId}/messages?page=0&size=50
- POST /api/v1/chat/conversations/{roomId}/messages
- PATCH /api/v1/chat/conversations/{roomId}/read
- GET /api/v1/chat/users?q=display-name
- GET /api/v1/chat/presence/{userId}

### Notification

- GET /api/v1/notifications?page=0&size=30
- GET /api/v1/notifications/unread-count
- PATCH /api/v1/notifications/{id}/read
- PATCH /api/v1/notifications/read-all
- DELETE /api/v1/notifications/{id}
- GET /api/v1/notifications/preferences
- PUT /api/v1/notifications/preferences

All user-scoped endpoints derive the actor/recipient from JWT sub; clients cannot choose another user's recipient ID.

## WebSocket

STOMP endpoint: /ws

Client CONNECT must include Authorization: Bearer <JWT>.

- Subscribe: /user/queue/chat
- Subscribe: /user/queue/notifications
- Send: /app/chat/{roomId}/send
- Send: /app/chat/{roomId}/typing

Room membership is checked on every send/typing/read operation. Private user destinations are used for delivery; clients do not subscribe to arbitrary room topics.

Current presence tracking is process-local. Before horizontally scaling Chat Service, move presence/session coordination to Redis and use a shared STOMP broker or cross-instance relay.

## User Directory integration

Chat Service calls User Service internal endpoints using X-Internal-Service-Token:

- User lookup and display-name search.
- Seller notification recipients (active OWNER/MANAGER memberships).
- Active ADMIN recipients.

Directory responses expose only the minimum profile fields required by Chat and Notification.

## Kafka events

User and Product Service use transactional outboxes. Their event envelope contains:

- eventId, eventType, eventVersion, occurredAt, producer
- aggregateType, aggregateId
- payload
- recipient

Recipient routing:

- USER: one user ID.
- SELLER_MEMBERS: resolve active OWNER/MANAGER members through User Service.
- ROLE: ADMIN: resolve active administrators.

### User/Seller topics

- user.registered.v1
- user.password.changed.v1
- seller.created.v1
- seller.membership.invited.v1
- seller.membership.accepted.v1
- seller.membership.role-changed.v1
- seller.membership.suspended.v1
- seller.membership.reactivated.v1
- seller.membership.removed.v1
- seller.ownership.transferred.v1
- seller.verification.submitted.v1
- seller.verification.approved.v1
- seller.verification.rejected.v1
- seller.suspended.v1
- seller.reactivated.v1
- seller.closed.v1

### Product/Catalog topics

- brand.submitted.v1, brand.approved.v1, brand.rejected.v1
- category.submitted.v1, category.approved.v1, category.rejected.v1
- product.submitted.v1, product.approved.v1, product.rejected.v1
- listing.submitted.v1, listing.approved.v1, listing.rejected.v1
- listing.paused.v1, listing.archived.v1

### Order/Shipping topics

The Notification consumer also supports the existing flat Order/Shipping event payloads:

- order.created.v1
- order.confirmed.v1
- order.cancelled.v1
- shipment.status.v1

Order events carry a stable eventId and customerId. Shipment records now retain customer_id so shipment status events can notify both the customer and the seller's active OWNER/MANAGER members.

Order/Shipping payloads are not yet migrated to the same envelope as User/Product. They are consumed by a separate Kafka group until those contracts are standardized.

## Delivery channels

In-app notifications are persisted in Chat Service and pushed over STOMP. The existing Order Service Email Consumer continues to handle its current order/shipment email events. Email delivery for User/Product/Seller domain events is not enabled in this phase; it should be added as an independent Kafka consumer group rather than coupled to Notification persistence. Notification preferences currently control in-app delivery only.

## Reliability

- User/Product outbox rows are written in the same database transaction as the business state change.
- Outbox publishers retry until Kafka acknowledges the send.
- Notification consumers retry with backoff and publish failed records to <topic>.DLT.
- Notification persistence is idempotent by event and recipient.
- Kafka event history is not the notification read model; MongoDB notifications is.

## Seller catalog submission flow

Seller OWNER/MANAGER can submit Brand and Category proposals at /seller/catalog-requests.

1. Product Service creates a PENDING_REVIEW proposal with the submitting seller.
2. Product Outbox publishes brand.submitted.v1 or category.submitted.v1 to Admin recipients.
3. Admin moderation updates the proposal state.
4. Approval/rejection event is published in the same transaction.
5. Chat Service resolves the seller's active OWNER/MANAGER members, persists the notification and pushes it to the frontend.
6. Only approved Brand/Category records are available for seller product submissions/listings.

## Verification

- Product Service Flyway/context integration checks: GitHub Actions.
- User Service Flyway/integration checks: GitHub Actions.
- Frontend lint/build: GitHub Actions.
- Chat Service Maven verification and unit tests: GitHub Actions.

Run Chat Service checks locally from the repository root:

    mvn -f backend/chat-service/pom.xml verify
