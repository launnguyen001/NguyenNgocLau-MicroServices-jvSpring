# Backend services

The marketplace backend is organized as six independently deployable Spring Boot services.

| Domain service | Module directory | Port |
|---|---|---:|
| Catalog (existing foundation: `product-services`) | `backend/product-services` | 8081 |
| Order | `backend/order-service` | 8082 |
| User & Seller | `backend/user-seller-service` | 8083 |
| Listing & Pricing | `backend/listing-pricing-service` | 8084 |
| Inventory | `backend/inventory-service` | 8085 |
| Payment & Wallet | `backend/payment-wallet-service` | 8086 |

Each module has its own Maven build and Spring Boot entry point. Database, Redis and Kafka wiring is intentionally left for the CLI integration task.
