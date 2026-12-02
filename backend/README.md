# Backend services

| Service | Port | Database |
|---|---:|---|
| product-services | 8081 | PostgreSQL + MongoDB |
| user-service | 8082 | PostgreSQL |
| shipping-service | 8083 | PostgreSQL |
| admin-service | 8084 | PostgreSQL |
| order-service | 8085 | MariaDB |
| chat-service | 8086 | MongoDB |

See docs/architecture/service-boundaries.md for ownership and integrity rules. Supply connection details through local environment variables; never commit credentials.
