# Marketplace service boundaries

## Six services and ownership

- Product (`backend/product-service/`): Brand, Category, Product, ProductListing, Inventory, Review; PostgreSQL + MongoDB for dynamic specifications.
- User (`backend/user-service/`): User, Credential, Role/Permission, SellerProfile/Membership, Address, SellerPayoutAccount; PostgreSQL. Wallet/Ledger belongs to Order/Finance; voucher definitions and redemption belong to a future Promotion module/service.
- Shipping (`backend/shipping-service/`): Shipment, TrackingEvent, Carrier; PostgreSQL.
- Admin (`backend/admin-service/`): Complaint, Dispute, AuditLog, Moderation; PostgreSQL.
- Order (`backend/order-service/`): Cart, Order, Payment, Commission, Settlement; MariaDB.
- Chat (`backend/chat-service/`): Conversation, Message, Notification; MongoDB.

## Shared instances

- PostgreSQL: Product, User, Shipping, Admin.
- MariaDB: Order.
- MongoDB: Product, Chat, using separate logical databases/collections.

A shared database instance does not mean shared table ownership. Each service owns its write model. Foreign keys are permitted only inside a service boundary. Cross-service references use IDs and APIs/events; no cross-service FK and no direct querying another service's tables.

Connection endpoints, database names and credentials are environment-specific and must be verified against DDEV configuration during CLI acceptance. No credentials are committed. Relational services use ddl-auto=validate; schema migration is a separately reviewed task.
