# Marketplace service boundaries

## Domain ownership

| Service | Owns | Must not own |
|---|---|---|
| User & Seller | User profile, seller onboarding, seller/store profile and seller status | Catalog records, listing prices, stock, orders or payment ledger |
| Catalog | Canonical product identity and product attributes/specifications | Seller listing, price, available stock, order and payment state |
| Listing & Pricing | Seller-specific listing, offer and price rules | Canonical product identity, inventory reservation, order/payment lifecycle |
| Inventory | Stock balance, reservation, reservation expiry and stock compensation | Product description, listing price, order aggregate or payment state |
| Order | Checkout/order aggregate, order snapshots and checkout Saga orchestration | Inventory balance or payment ledger |
| Payment & Wallet | Payment intent/transaction and wallet ledger | Order lifecycle or inventory balance |

## Shared infrastructure constraints

- All six services use the same three existing database instances; do not provision one database instance per service.
- A service owns its tables and write model. Shared infrastructure does not mean shared domain ownership.
- Never create a foreign key from one service's tables to another service's tables.
- Cross-service references are identifiers only. Resolve them through service APIs or asynchronous events.
- Order lines retain immutable product/listing/price snapshots needed to preserve the order's historical meaning.
- Redis is a coordination/cache layer, not the authoritative source for durable stock, order or payment state.
- Kafka carries domain events and Saga messages. Consumers must be idempotent.
- Inventory owns reservation and release/compensation operations. Order owns checkout Saga orchestration.
- Flash-sale pricing/offer rules belong to Listing & Pricing; stock reservation and atomic stock protection belong to Inventory.

## Integration deferred to CLI

This change creates application modules only. It deliberately does not add datasource URLs, credentials, schema creation, Redis/Kafka broker settings, containers, or connection tests. Those are reserved for the subsequent CLI integration and acceptance task.
