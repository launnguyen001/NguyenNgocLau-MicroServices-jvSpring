# Backend services

| Service | Port | Database |
|---|---:|---|
| product-service | 8081 | PostgreSQL + MongoDB |
| user-service | 8082 | PostgreSQL |
| shipping-service | 8083 | PostgreSQL |
| admin-service | 8084 | PostgreSQL |
| order-service | 8085 | MariaDB |
| chat-service | 8086 | MongoDB |

## Database configuration

The DDEV database endpoints are shared instances: PostgreSQL is `postgres:5432` inside DDEV and `127.0.0.1:5433` from the host; MariaDB is `db:3306` inside DDEV and `127.0.0.1:3307` from the host; MongoDB is `mongo:27017` inside DDEV and `127.0.0.1:27018` from the host. The Java services currently run outside DDEV, so use the host endpoints in local environment files.

The DDEV PostgreSQL instance currently contains `product` (besides the built-in `postgres` database). MariaDB contains `db` and `test`. MongoDB is an unauthenticated shared instance; Product uses logical database `product` and Chat uses logical database `chat`. MongoDB creates logical databases when collections are first written.

Each module's `.env.example` documents its required variables, and each module loads its local `.env`. `.env` files are ignored by Git. Product's established variable names are retained. Relational modules use `ddl-auto=validate` so schema changes remain controlled.

User, Shipping, and Admin each have a separate database (`user_service`, `shipping_service`, `admin_service`) and matching non-superuser role on the existing PostgreSQL instance. Their generated credentials are stored only in ignored local `.env` files. Database ownership is provisioned; application tables and schemas have not been created. Relational services use `ddl-auto=validate`, so schema changes remain a separately reviewed task.

See docs/architecture/service-boundaries.md for ownership and integrity rules. Services own their data; cross-service references use identifiers, never foreign keys or direct table access.
