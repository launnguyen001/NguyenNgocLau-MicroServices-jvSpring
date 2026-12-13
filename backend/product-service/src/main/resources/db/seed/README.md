# Demo catalog seed

Run `scripts/seed-demo-product-catalog.sh` from the repository root while the local PostgreSQL, MongoDB, and OpenSearch containers are running. The script is repeatable and uses stable IDs/upserts.

It creates 50 approved catalog products, one listing for each product, and two active SKUs per listing. Listing moderation states are split evenly between `PENDING_REVIEW` and `APPROVED`; this keeps the Product Service rule that sellers can only list approved catalog products. Each SKU receives a specification document in MongoDB, and the products are indexed in OpenSearch.

The seed also creates `seller2@example.test` and `seller3@example.test`, their seller profiles and active owner memberships in User Service. Configure `DEMO_SELLER_2_PASSWORD` and `DEMO_SELLER_3_PASSWORD` in `backend/user-service/.env`; the User Service credential seeder stores their password hashes at application startup.
