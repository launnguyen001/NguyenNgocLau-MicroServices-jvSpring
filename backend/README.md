# Backend services

| Service | Port | Database |
|---|---:|---|
| product-services | 8081 | PostgreSQL + MongoDB |
| user-service | 8082 | PostgreSQL |
| shipping-service | 8083 | PostgreSQL |
| admin-service | 8084 | PostgreSQL |
| order-service | 8085 | MariaDB |
| chat-service | 8086 | MongoDB |

## Database configuration

The DDEV database endpoints are shared instances: PostgreSQL is `postgres:5432` inside DDEV and `127.0.0.1:5433` from the host; MariaDB is `db:3306` inside DDEV and `127.0.0.1:3307` from the host; MongoDB is `mongo:27017` inside DDEV and `127.0.0.1:27018` from the host. The Java services currently run outside DDEV, so use the host endpoints in local environment files.

The DDEV PostgreSQL instance currently contains the `product` database. MariaDB contains `db` and `test`. MongoDB is an unauthenticated shared instance; Product uses logical database `product` and Chat uses logical database `chat`. MongoDB creates logical databases when collections are first written.

Each module's `.env.example` documents its required variables. Copy it to `.env` only after setting its database name and credentials. `.env` files are ignored by Git. User, Shipping, and Admin need separate PostgreSQL databases and credentials; those values are intentionally left as `<SET_ME>` until established. Order needs a dedicated MariaDB account/password; the DDEV endpoint's presence does not establish service credentials. Product's established variable names are retained. Relational modules use `ddl-auto=validate` so schema changes remain controlled.

See docs/architecture/service-boundaries.md for ownership and integrity rules. Services own their data; cross-service references use identifiers, never foreign keys or direct table access.
