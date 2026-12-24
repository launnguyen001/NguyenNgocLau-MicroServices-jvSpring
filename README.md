# NguyenNgocLau Microservices — Marketplace đa nhà bán

Nền tảng thương mại điện tử đa nhà bán (multi-vendor marketplace) được xây dựng bằng Java và Spring Boot theo kiến trúc Microservices.

Dự án hướng đến việc hỗ trợ nhiều Seller cùng kinh doanh trên một nền tảng, bao gồm quản lý danh mục sản phẩm, listing, tồn kho, giỏ hàng, đơn hàng, thanh toán, hoa hồng, công nợ Seller, kế toán ghi sổ kép, quyết toán, chi trả, vận chuyển, đánh giá và quản trị hệ thống.

> **Phạm vi tài liệu:** README mô tả kiến trúc và định hướng nghiệp vụ đã thống nhất. Những thành phần được ghi là “dự kiến”, “mục tiêu” hoặc “chờ triển khai” không được hiểu là đã có implementation trong source code.

---

## Mục lục

1. [Tổng quan dự án](#1-tổng-quan-dự-án)
2. [Kiến trúc hệ thống](#2-kiến-trúc-hệ-thống)
3. [Công nghệ và hạ tầng](#3-công-nghệ-và-hạ-tầng)
4. [Các Microservices](#4-các-microservices)
5. [Kiến trúc cơ sở dữ liệu](#5-kiến-trúc-cơ-sở-dữ-liệu)
6. [Mô hình nghiệp vụ cốt lõi](#6-mô-hình-nghiệp-vụ-cốt-lõi)
7. [Finance và kế toán](#7-finance-và-kế-toán)
8. [Giao tiếp liên dịch vụ](#8-giao-tiếp-liên-dịch-vụ)
9. [Các luồng nghiệp vụ chính](#9-các-luồng-nghiệp-vụ-chính)
10. [Cấu trúc repository](#10-cấu-trúc-repository)
11. [Môi trường phát triển](#11-môi-trường-phát-triển)
12. [Cấu hình ứng dụng](#12-cấu-hình-ứng-dụng)
13. [Chiến lược schema và migration](#13-chiến-lược-schema-và-migration)
14. [Nguyên tắc kỹ thuật](#14-nguyên-tắc-kỹ-thuật)
15. [Lộ trình triển khai](#15-lộ-trình-triển-khai)
16. [Tài liệu liên quan](#16-tài-liệu-liên-quan)
17. [Trạng thái dự án](#17-trạng-thái-dự-án)

---

## 1. Tổng quan dự án

### 1.1. Mục tiêu

Xây dựng một Marketplace nơi nhiều Seller độc lập có thể đăng bán sản phẩm trên cùng nền tảng. Hệ thống phân tách các miền nghiệp vụ để mỗi Service có thể phát triển, kiểm thử và quản lý dữ liệu trong ranh giới trách nhiệm riêng.

Các năng lực nghiệp vụ chính:

| Miền nghiệp vụ | Năng lực |
|---|---|
| Identity và User | Tài khoản, thông tin người dùng, xác thực và phân quyền |
| Seller | Hồ sơ, xác minh và thông tin nhận thanh toán |
| Product Catalog | Thương hiệu, danh mục và sản phẩm chuẩn |
| Product Listing | SKU, giá và trạng thái đăng bán của từng Seller |
| Inventory | Tồn kho, reservation, giải phóng hàng và lịch sử biến động |
| Cart và Order | Giỏ hàng, checkout, đơn tổng và đơn con theo Seller |
| Payment và Refund | Thu tiền, theo dõi giao dịch và hoàn tiền |
| Commission | Tính và ghi nhận hoa hồng Marketplace |
| Wallet và Ledger | Công nợ Seller, khoản tiền bị giữ và kế toán ghi sổ kép |
| Settlement và Payout | Quyết toán và chi trả Seller |
| Shipping | Vận chuyển, tracking và giao nhận |
| Review | Đánh giá sản phẩm |
| Admin | Khiếu nại, tranh chấp, kiểm duyệt và audit |
| Chat | Hội thoại, tin nhắn và thông báo |

### 1.2. Các nguyên tắc thiết kế cấp dự án

- Phân chia hệ thống theo bounded context và service ownership.
- Mỗi Service sở hữu write model và quy tắc nghiệp vụ của mình.
- Không sử dụng Foreign Key xuyên qua ranh giới Service.
- Không truy vấn trực tiếp bảng của Service khác.
- Tích hợp qua API hoặc Event Contract.
- Dữ liệu tiền tệ sử dụng kiểu số thập phân chính xác và mã tiền tệ.
- Các thao tác có thể retry phải được thiết kế idempotent.
- Giao dịch tài chính đã ghi sổ phải có khả năng truy vết và không bị sửa/xóa tùy tiện.

---

## 2. Kiến trúc hệ thống

### 2.1. Sáu Microservices

Hệ thống hiện được tổ chức thành sáu Service:

| Service | Port phát triển | Trách nhiệm chính |
|---|---:|---|
| Product Service | 8081 | Catalog, listing, inventory và review |
| User Service | 8082 | Identity, customer, seller và authorization |
| Shipping Service | 8083 | Shipment, carrier, tracking và delivery |
| Admin Service | 8084 | Quản trị, complaint, dispute, moderation và audit |
| Order Service | 8085 | Cart, order và Finance Module |
| Chat Service | 8086 | Conversation, message và notification |

Các port trên là port được tài liệu hóa trong backend README; cần kiểm tra cấu hình thực tế nếu thay đổi môi trường chạy.

### 2.2. Sơ đồ kiến trúc logic

```mermaid
flowchart TB
    CLIENT["Client Applications"]

    CLIENT --> PRODUCT["Product Service"]
    CLIENT --> USER["User Service"]
    CLIENT --> ORDER["Order Service"]
    CLIENT --> SHIPPING["Shipping Service"]
    CLIENT --> ADMIN["Admin Service"]
    CLIENT --> CHAT["Chat Service"]

    PRODUCT --> PG[("PostgreSQL")]
    USER --> PG
    SHIPPING --> PG
    ADMIN --> PG

    PRODUCT --> MONGO[("MongoDB")]
    CHAT --> MONGO

    ORDER --> MARIA[("MariaDB")]

    ORDER -. "API / Events" .-> PRODUCT
    ORDER -. "API / Events" .-> USER
    ORDER -. "API / Events" .-> SHIPPING
    ORDER -. "API / Events" .-> ADMIN
    ORDER -. "API / Events" .-> CHAT
```

Sơ đồ mô tả ownership và các hướng tích hợp ở mức khái niệm. Nó không thay thế API specification hoặc Event Contract; producer, consumer và chiều gọi thực tế phải được xác định theo từng use case.

### 2.3. Finance không phải Service thứ bảy

Finance là một module nghiệp vụ thuộc **Order Service**, sử dụng cùng logical database MariaDB của Order Service. Finance có package boundary riêng, không phải một Microservice độc lập.

---

## 3. Công nghệ và hạ tầng

### 3.1. Công nghệ chính

| Thành phần | Công nghệ / định hướng |
|---|---|
| Ngôn ngữ | Java |
| Backend framework | Spring Boot |
| ORM | Spring Data JPA / Hibernate |
| Relational database | PostgreSQL, MariaDB |
| Document database | MongoDB |
| Database migration | Flyway hoặc Liquibase, theo quyết định triển khai |
| Container và môi trường phát triển | DDEV / Docker |
| API | REST |
| Real-time communication | WebSocket khi nghiệp vụ yêu cầu |

### 3.2. Hạ tầng mở rộng

Redis và Apache Kafka là các thành phần hạ tầng mục tiêu cho những luồng cần cache, xử lý đồng thời và trao đổi sự kiện. Không được mặc định rằng chúng đã được provision hoặc tích hợp hoàn chỉnh chỉ dựa trên README này.

Các mục tiêu sử dụng dự kiến:

- **Redis:** atomic stock reservation, flash-sale counter, cache và rate limiting.
- **Kafka:** phát và nhận domain events, phối hợp xử lý bất đồng bộ.
- **Transactional Outbox:** bảo đảm event được phát nhất quán với transaction dữ liệu.
- **Saga:** điều phối quy trình xuyên nhiều Service và thực hiện compensation khi một bước thất bại.

Trạng thái triển khai thực tế phải được xác nhận từ dependency, cấu hình và môi trường chạy.

---

## 4. Các Microservices

### 4.1. Product Service

**Persistence:** PostgreSQL + MongoDB.

Quản lý Catalog, listing, tồn kho và đánh giá sản phẩm.

Entity/Document mục tiêu:

- Brand
- Category
- Product
- ProductImage
- ProductListing
- Inventory
- InventoryReservation
- InventoryMovement
- Review
- ReviewImage
- ProductSpecification
- SpecificationTemplate

Quy tắc nghiệp vụ:

- Product đại diện cho sản phẩm chuẩn trong Catalog.
- ProductListing đại diện cho một đề nghị bán của một Seller.
- Nhiều Seller có thể tạo Listing cho cùng một Product.
- Mỗi Listing có SKU, giá, trạng thái và tồn kho riêng.
- Inventory được quản lý theo Listing, không chỉ theo Product.
- Reservation phải hỗ trợ expiration, release, retry và idempotency.
- Review cần được xác minh điều kiện đánh giá thông qua dữ liệu/contract từ Order Service.
- Seller ID, Customer ID và Order ID là external identifiers, không phải quan hệ FK sang Service khác.

PostgreSQL quản lý dữ liệu quan hệ. MongoDB phù hợp với đặc tính sản phẩm có cấu trúc linh hoạt.

### 4.2. User Service

**Persistence:** PostgreSQL.

Quản lý tài khoản, thông tin người dùng, phân quyền và hồ sơ Seller.

Entity mục tiêu:

- User
- Credential
- AuthIdentity
- Role
- Permission
- UserRole
- RolePermission
- SellerProfile
- SellerMembership
- UserAddress
- SellerAddress
- SellerPayoutAccount

Quy tắc nghiệp vụ:

- User và SellerProfile là hai khái niệm riêng biệt.
- Một User có thể tham gia SellerProfile thông qua SellerMembership; trạng thái seller được suy ra từ membership và trạng thái hồ sơ, không lưu cờ `is_seller` riêng.
- Một SellerProfile có thể có nhiều thành viên với vai trò owner, manager hoặc staff.
- Trạng thái tài khoản và trạng thái xác minh Seller phải được quản lý độc lập.
- Credential chỉ lưu password hash, không lưu plaintext password.
- Thông tin tài khoản nhận tiền phải được bảo vệ và mã hóa phù hợp.
- SellerPayoutAccount lưu thông tin đích nhận tiền, không phải số dư ví.
- Wallet/ledger thuộc Order/Finance; định nghĩa và đổi voucher thuộc Promotion trong lộ trình tương lai. Các service khác chỉ tham chiếu `user_id` hoặc `seller_id`, không tạo FK xuyên database.

### 4.3. Order Service

**Persistence:** MariaDB.

Quản lý Cart, Checkout và vòng đời đơn hàng.

Entity mục tiêu:

- Cart
- CartItem
- CustomerOrder
- SellerSubOrder
- OrderItem
- OrderAddressSnapshot
- OrderStatusHistory
- OrderCancellation
- OrderIdempotency

Quy tắc nghiệp vụ:

- Một CustomerOrder có thể chứa sản phẩm từ nhiều Seller.
- Checkout phân tách CustomerOrder thành các SellerSubOrder.
- Mỗi SellerSubOrder thuộc về một Seller.
- OrderItem lưu snapshot thông tin thương mại tại thời điểm đặt hàng.
- Giá lịch sử không được tính lại từ Product hoặc Listing hiện tại.
- Checkout phải xác minh lại Listing, giá và khả năng giữ hàng.
- Tạo đơn phải hỗ trợ idempotency để tránh tạo đơn trùng khi client retry.

### 4.4. Finance Module

**Owner:** Order Service  
**Persistence:** MariaDB.

Finance quản lý thanh toán, hoàn tiền, commission, công nợ Seller, ledger, settlement, payout và reconciliation.

Các domain mục tiêu:

- Payment
- Refund
- Commission
- Wallet
- Ledger
- Settlement
- Payout
- Reconciliation
- Webhook

Chi tiết được trình bày tại [Finance và kế toán](#7-finance-và-kế-toán).

### 4.5. Shipping Service

**Persistence:** PostgreSQL.

Entity mục tiêu:

- Carrier
- Shipment
- ShipmentItem
- TrackingEvent
- ShippingAddressSnapshot
- ShippingFee
- DeliveryAttempt

Quy tắc nghiệp vụ:

- Shipment tham chiếu SellerSubOrder bằng external ID.
- ShipmentItem tham chiếu OrderItem bằng external ID.
- Không tạo FK sang MariaDB của Order Service.
- Tracking history cần được bảo toàn.
- Vòng đời giao hàng được quản lý trong Shipping Service; thay đổi trạng thái Order được đồng bộ qua API/Event Contract.

### 4.6. Admin Service

**Persistence:** PostgreSQL.

Entity mục tiêu:

- Complaint
- Dispute
- DisputeEvidence
- ModerationCase
- AdminAction
- AuditLog
- FinancialAdjustmentRequest
- AdminNote

Quy tắc nghiệp vụ:

- Admin tiếp nhận và xử lý khiếu nại, tranh chấp và kiểm duyệt.
- Admin có thể tạo yêu cầu điều chỉnh tài chính.
- Admin không ghi hoặc sửa Ledger trực tiếp.
- Finance chịu trách nhiệm xác thực và thực hiện nghiệp vụ điều chỉnh.
- Các hành động quản trị nhạy cảm phải có audit trail.

### 4.7. Chat Service

**Persistence:** MongoDB.

Document/collection mục tiêu:

- Conversation
- Message
- MessageAttachment
- MessageReadReceipt
- Notification
- NotificationDelivery

Quy tắc nghiệp vụ:

- Conversation có thể tham chiếu Order bằng external ID.
- User và Order không phải dữ liệu do Chat Service sở hữu.
- Message history được quản lý độc lập.
- Attachment nên lưu object-storage reference thay vì binary trực tiếp trong document, trừ khi có quyết định khác.
- Notification cần trạng thái xử lý và retry policy.
- Phạm vi Notification cần được thống nhất để tránh trùng lặp với một Notification capability độc lập trong tương lai.

---

## 5. Kiến trúc cơ sở dữ liệu

### 5.1. Database topology

Sáu Service sử dụng ba database engine instances dùng chung:

| Database engine | Các Service sử dụng |
|---|---|
| PostgreSQL | Product, User, Shipping, Admin |
| MariaDB | Order (bao gồm Finance Module) |
| MongoDB | Product, Chat |

Dùng chung engine instance không đồng nghĩa dùng chung quyền sở hữu bảng hoặc cho phép Service truy cập dữ liệu của nhau.

### 5.2. Logical database allocation

| Service | Engine | Logical database |
|---|---|---|
| Product | PostgreSQL | `product` |
| Product | MongoDB | `product` |
| User | PostgreSQL | `user_service` |
| Order + Finance | MariaDB | `db` |
| Shipping | PostgreSQL | `shipping_service` |
| Admin | PostgreSQL | `admin_service` |
| Chat | MongoDB | `chat` |

Tên database trên phản ánh cấu hình được ghi nhận trong tài liệu backend hiện tại. Khi thay đổi, cần cập nhật đồng bộ cấu hình, tài liệu và kiểm thử kết nối.

### 5.3. Database ownership

- Mỗi Service chỉ quản lý schema/collection thuộc ownership của mình.
- Không truy vấn trực tiếp bảng của Service khác.
- Không tạo cross-service foreign key.
- Không tạo JPA relationship xuyên Service.
- External ID được dùng để tham chiếu dữ liệu do Service khác sở hữu.
- Khi cần dữ liệu ngoài Service, sử dụng API hoặc Event/read model được thiết kế rõ ràng.

Ví dụ: OrderItem lưu `productId`, `listingId` và `sellerId` như các external identifiers. Order Service không tạo FK đến Product hoặc User database.

### 5.4. Endpoint phát triển DDEV

Các endpoint từ host được backend README ghi nhận:

| Database | Host | Port |
|---|---|---:|
| PostgreSQL | `127.0.0.1` | `5433` |
| MariaDB | `127.0.0.1` | `3307` |
| MongoDB | `127.0.0.1` | `27018` |
| Redis | `127.0.0.1` | `6379` |
| Kafka (host listener) | `127.0.0.1` | `9094` |
| OpenSearch HTTP | `127.0.0.1` | `9200` |

Khi ứng dụng chạy bên trong DDEV network, hostname/port nội bộ có thể khác. Không sử dụng host endpoint thay cho internal endpoint một cách máy móc.

Redis, Kafka và OpenSearch được khai báo trong `.ddev/docker-compose.infrastructure.yaml`. PostgreSQL tạo các database và role `product`, `user_service`, `admin_service`, `shipping_service` khi khởi tạo volume mới. Với volume đã tồn tại, script `.ddev/postgres/init/10-create-service-databases.sh` có thể chạy lại an toàn để bổ sung database/role còn thiếu.

---

## 6. Mô hình nghiệp vụ cốt lõi

### 6.1. Product và ProductListing

Hai khái niệm này không được gộp làm một.

```text
Product
  |
  +--- ProductListing (Seller A)
  |
  +--- ProductListing (Seller B)
  |
  +--- ProductListing (Seller C)
```

- **Product:** sản phẩm chuẩn trong Catalog.
- **ProductListing:** một Seller cụ thể đang chào bán Product.
- Mỗi Listing có SKU, giá, trạng thái bán và tồn kho riêng.

### 6.2. Multi-vendor Order

```text
CustomerOrder
   |
   +--- SellerSubOrder A
   |       |
   |       +--- OrderItem 1
   |       +--- OrderItem 2
   |
   +--- SellerSubOrder B
           |
           +--- OrderItem 3
           +--- OrderItem 4
```

CustomerOrder là đơn tổng của khách hàng. SellerSubOrder là đơn con được tách theo Seller, phục vụ fulfillment, commission, settlement và payout.

### 6.3. Snapshot principle

OrderItem phải lưu snapshot các thông tin thương mại tại thời điểm đặt hàng, tối thiểu gồm:

- Product ID và Listing ID.
- Seller ID.
- SKU và tên sản phẩm.
- Đơn giá, số lượng, discount.
- Commission snapshot nếu áp dụng.
- Currency.

Địa chỉ giao nhận cũng phải được snapshot. Dữ liệu lịch sử không được phụ thuộc vào việc Seller thay đổi giá hoặc sửa thông tin sản phẩm sau khi đơn được tạo.

---

## 7. Finance và kế toán

### 7.1. Cấu trúc module

Finance thuộc Order Service nhưng có package boundary riêng:

```text
order-service/
└── finance/
    ├── payment/
    ├── refund/
    ├── commission/
    ├── wallet/
    ├── ledger/
    ├── settlement/
    ├── payout/
    ├── reconciliation/
    └── webhook/
```

### 7.2. Entity inventory mục tiêu

| Domain | Entity |
|---|---|
| Payment | PaymentIntent, PaymentAttempt, PaymentTransaction, PaymentMethod, PaymentWebhookEvent |
| Refund | RefundRequest, RefundTransaction |
| Commission | CommissionRule, CommissionSnapshot, CommissionTransaction |
| Wallet | SellerWallet, WalletHold |
| Ledger | LedgerAccount, LedgerTransaction, LedgerEntry |
| Settlement | SettlementBatch, SettlementItem |
| Payout | Payout, PayoutAttempt |
| Reconciliation | ReconciliationRecord |
| Adjustment và idempotency | FinancialAdjustment, IdempotencyRecord |

Đây là entity inventory ở mức thiết kế; trước khi tạo bảng phải hoàn thiện cardinality, state machine, constraints, indexes và migration.

### 7.3. Double-entry Ledger

Hệ thống đã chọn mô hình kế toán ghi sổ kép.

Nguyên tắc:

**Tổng Debit = Tổng Credit theo từng loại tiền tệ.**

Mỗi LedgerTransaction khi được POSTED phải có tối thiểu hai LedgerEntry và phải cân bằng. Một giao dịch đã POSTED không được sửa hoặc xóa; sai sót được xử lý bằng reversal hoặc adjustment transaction có liên kết truy vết.

Ví dụ minh họa: khách hàng thanh toán 1.000.000 VND, commission Marketplace giả định 10%.

| Nghiệp vụ | Debit | Credit |
|---|---:|---:|
| Ghi nhận tiền thu | Payment Clearing 1.000.000 | Customer Order Liability 1.000.000 |
| Ghi nhận commission | Customer Order Liability 100.000 | Commission Revenue 100.000 |
| Ghi nhận công nợ Seller | Customer Order Liability 900.000 | Seller Payable 900.000 |
| Chi trả Seller | Seller Payable 900.000 | Bank/Cash 900.000 |

Đây chỉ là ví dụ giải thích luồng hạch toán, không phải Chart of Accounts hoặc chính sách kế toán đã được phê duyệt. Tài khoản kế toán, thuế, phí payment provider và thời điểm ghi nhận doanh thu cần được chốt riêng.

### 7.4. Phân biệt Payment và Ledger

| Payment | Ledger |
|---|---|
| Ghi nhận giao dịch với payment provider | Ghi nhận tác động kế toán nội bộ |
| Có provider reference | Có ledger transaction reference |
| Theo dõi kết quả thanh toán | Theo dõi bút toán Debit/Credit |
| Có thể nhận webhook | Có quy trình posting |
| Hoàn tiền qua provider | Ghi nhận bút toán hoàn tiền/reversal tương ứng |

PaymentTransaction không thay thế LedgerTransaction. Một giao dịch Payment có thể tạo ra nhiều bút toán Ledger.

### 7.5. Wallet, Settlement và Payout

Cần phân biệt rõ:

- **Pending balance:** khoản chưa đủ điều kiện khả dụng.
- **Held balance:** khoản đang bị giữ.
- **Available balance:** khoản đủ điều kiện sử dụng/chi trả.
- **Settled amount:** khoản đã được đưa vào quyết toán.
- **Paid amount:** khoản đã thực sự được chi trả.

Ledger là nguồn dữ liệu kế toán gốc. Wallet là mô hình phục vụ quản lý số dư/nghĩa vụ Seller. Không cho phép payout vượt số dư khả dụng hoặc sử dụng khoản tiền đang hold.

SettlementBatch tập hợp các nghĩa vụ đủ điều kiện quyết toán. Payout đại diện cho yêu cầu chuyển tiền đến tài khoản nhận tiền của Seller.

### 7.6. Finance invariants

- LedgerTransaction POSTED phải cân bằng Debit/Credit theo currency.
- Không cho phép POSTED transaction rỗng hoặc mất cân bằng.
- Posted entries bất biến; sửa sai bằng reversal/adjustment.
- Refund không vượt số tiền còn có thể hoàn.
- Webhook trùng không được xử lý tài chính lặp.
- Payout không vượt số dư khả dụng.
- Tiền đang hold không được chi trả.
- Settlement phải truy vết được nghĩa vụ tài chính nguồn.
- Financial operation phải hỗ trợ idempotency.
- Thao tác tài chính nhạy cảm phải có audit trail.

---

## 8. Giao tiếp liên dịch vụ

### 8.1. Nguyên tắc giao tiếp

- **REST API:** truy vấn hoặc thao tác cần phản hồi đồng bộ.
- **Domain Events:** thông báo thay đổi nghiệp vụ bất đồng bộ.
- **External IDs:** tham chiếu dữ liệu do Service khác sở hữu.
- **Read model:** chỉ triển khai khi có nhu cầu truy vấn liên miền được xác định rõ; không biến nó thành quyền đọc tùy ý database của Service khác.

### 8.2. Event dự kiến

| Event | Producer dự kiến | Consumer dự kiến |
|---|---|---|
| ProductPublished | Product | Các consumer Catalog/Search |
| InventoryReserved | Product | Order |
| InventoryReservationExpired | Product | Order |
| OrderCreated | Order | Product, Shipping, Admin, Chat |
| OrderCancelled | Order | Product, Finance, Shipping |
| PaymentSucceeded | Finance | Order và các consumer liên quan |
| PaymentFailed | Finance | Order |
| RefundRequested | Finance | Order/Admin khi cần |
| RefundCompleted | Finance | Order, Admin |
| ShipmentCreated | Shipping | Order, Chat |
| ShipmentDelivered | Shipping | Order và Finance theo policy |
| DisputeOpened | Admin | Finance, Order |
| SettlementCompleted | Finance | Admin, Chat |

Danh sách này là event inventory dự kiến. Trước khi triển khai phải chốt schema, version, producer/consumer ownership, delivery semantics và retry policy.

### 8.3. Reliability patterns mục tiêu

- Transactional Outbox.
- Idempotent Consumer.
- Retry và Dead Letter Queue.
- Event Versioning.
- Saga Orchestration.
- Compensation Transaction.

Kafka không thay thế database transaction. Redis không thay thế dữ liệu tồn kho bền vững trong database.

---

## 9. Các luồng nghiệp vụ chính

### 9.1. Checkout

```mermaid
flowchart TD
    A["Customer Checkout"] --> B["Validate Cart"]
    B --> C["Revalidate Listing and Price"]
    C --> D["Reserve Inventory"]
    D --> E{"Reservation successful?"}
    E -- "No" --> F["Reject Checkout"]
    E -- "Yes" --> G["Create CustomerOrder"]
    G --> H["Split SellerSubOrders"]
    H --> I["Create PaymentIntent"]
    I --> J["Process Payment"]
    J --> K{"Payment successful?"}
    K -- "No" --> L["Release / Compensate Reservation"]
    K -- "Yes" --> M["Confirm Order"]
    M --> N["Record Financial Transactions"]
    N --> O["Continue Fulfillment"]
```

Order Service điều phối checkout. Mỗi Service vẫn phải tự quản lý transaction và compensation thuộc phạm vi của mình. Chi tiết thứ tự xác nhận Order, Payment và Inventory cần được chốt trong Saga design.

### 9.2. Inventory reservation

```text
Checkout Request
      |
      v
Validate Listing
      |
      v
Reserve Inventory
      |
      +---- Failed ------> Reject Checkout
      |
      v
Reservation Created
      |
      v
Payment Processing
      |
      +---- Failed ------> Release Reservation
      |
      v
Payment Confirmed
      |
      v
Continue Order Processing
```

Reservation cần hỗ trợ atomic stock update, expiration, idempotency, retry, release và concurrency control.

### 9.3. Seller settlement

```text
Payment Collected
      |
      v
Commission Calculated
      |
      v
Seller Payable Recorded
      |
      v
Funds Held / Available
      |
      v
Settlement Eligibility Check
      |
      v
Settlement Batch
      |
      v
Payout
      |
      v
Reconciliation
```

Khách hàng thanh toán thành công không đồng nghĩa Seller đã nhận được tiền. Điều kiện giải phóng khoản giữ và thời điểm settlement cần theo policy được phê duyệt.

### 9.4. Refund

```text
Refund Request
      |
      v
Validate Refund Eligibility
      |
      v
Approve Refund
      |
      v
Execute Provider Refund
      |
      v
Verify Provider Result
      |
      v
Post Refund Ledger Entries
      |
      v
Update Refund Status
```

Refund cần hỗ trợ hoàn một phần/toàn bộ, chống xử lý lặp và ghi nhận bút toán tương ứng. Trình tự thực thi thực tế phải xử lý được trường hợp provider timeout hoặc kết quả chưa xác định.

---

## 10. Cấu trúc repository

Các thư mục hiện hữu cần được giữ theo cấu trúc remote. Cấu trúc logic dự kiến:

```text
NguyenNgocLau-MicroServices-jvSpring/
├── backend/
│   ├── product-service/
│   ├── user-service/
│   ├── shipping-service/
│   ├── admin-service/
│   ├── order-service/
│   └── chat-service/
├── docs/
│   ├── architecture/
│   ├── business/
│   └── implementation/
├── .ddev/
├── .env.example
├── .gitignore
└── README.md
```

Đây là sơ đồ định hướng, không phải yêu cầu tạo mới hoặc di chuyển thư mục. Trước khi thay đổi cấu trúc phải đối chiếu source hiện tại.

---

## 11. Môi trường phát triển

### 11.1. Yêu cầu

- JDK tương thích với phiên bản Spring Boot của từng Service.
- Maven hoặc Gradle theo build file hiện tại.
- Docker và DDEV.
- Git.
- Các database instances đã được khởi động.
- Biến môi trường kết nối database hợp lệ.

### 11.2. Khởi động DDEV

Từ thư mục dự án:

```bash
ddev start
```

Kiểm tra thông tin môi trường:

```bash
ddev describe
```

Các Java Service hiện được tài liệu backend mô tả là chạy từ host; vì vậy khi chạy ngoài DDEV, cần sử dụng host endpoint tương ứng.

Mỗi service có `.env.example` với endpoint DDEV cho Redis, Kafka và OpenSearch. Các file `.env` local tương ứng dùng cùng endpoint; database URL và credential của từng service nằm trong chính file đó. Redis, Kafka và OpenSearch hiện là hạ tầng local sẵn sàng kết nối; việc sử dụng chúng trong nghiệp vụ phụ thuộc vào cấu hình ứng dụng của từng service.

### 11.3. Kiểm tra kết nối database

Cần xác minh độc lập:

1. Database instance đang hoạt động.
2. Logical database tồn tại.
3. Database user có quyền truy cập phù hợp.
4. Connection URL và credential chính xác.
5. Service kết nối được database.
6. Migration chạy thành công.
7. Hibernate validation thành công.

DDEV khởi động thành công không đồng nghĩa tất cả Service đã kết nối database thành công.

---

## 12. Cấu hình ứng dụng

Mỗi Service phải sử dụng cấu hình và biến môi trường thuộc phạm vi của mình.

Ví dụ tên biến định hướng (cần đối chiếu với `.env.example` và application properties thực tế):

```dotenv
# Product Service
PRODUCT_POSTGRES_URL=
PRODUCT_POSTGRES_USERNAME=
PRODUCT_POSTGRES_PASSWORD=
PRODUCT_MONGODB_URI=

# User Service
USER_POSTGRES_URL=
USER_POSTGRES_USERNAME=
USER_POSTGRES_PASSWORD=

# Order Service
ORDER_MARIADB_URL=
ORDER_MARIADB_USERNAME=
ORDER_MARIADB_PASSWORD=

# Shipping Service
SHIPPING_POSTGRES_URL=
SHIPPING_POSTGRES_USERNAME=
SHIPPING_POSTGRES_PASSWORD=

# Admin Service
ADMIN_POSTGRES_URL=
ADMIN_POSTGRES_USERNAME=
ADMIN_POSTGRES_PASSWORD=

# Chat Service
CHAT_MONGODB_URI=
```

Không sao chép nguyên ví dụ này vào môi trường nếu tên biến không khớp cấu hình ứng dụng.

Quy tắc bảo mật:

- Không commit `.env` chứa credential thật.
- Không hard-code password hoặc token trong source.
- Không ghi credential, access token hoặc thông tin ngân hàng nhạy cảm vào log.
- Không sử dụng tài khoản database có quyền cao hơn nhu cầu của Service.

---

## 13. Chiến lược schema và migration

### 13.1. Migration ownership

Mỗi Service sở hữu schema và migration của mình, kể cả khi nhiều Service dùng chung một database engine instance.

- Migration chỉ thay đổi dữ liệu/schema thuộc Service đó.
- Không sửa bảng của Service khác.
- Không chỉnh sửa migration đã áp dụng trên môi trường dùng chung; tạo migration mới để thay đổi.
- Migration phải có version, review và test.
- Không dùng Hibernate schema update để thay thế migration.

### 13.2. Hibernate

Các relational Service sử dụng:

```properties
spring.jpa.hibernate.ddl-auto=validate
```

Schema phải được tạo và cập nhật qua migration được quản lý.

### 13.3. Quy ước dữ liệu

| Loại dữ liệu | Quy ước |
|---|---|
| Primary key | UUID theo chiến lược ID thống nhất của dự án |
| Money | BigDecimal |
| Currency | Mã tiền tệ ISO 4217 |
| Timestamp | Instant, lưu UTC |
| Quantity | Kiểu số phù hợp với miền nghiệp vụ |
| Enum | Lưu dạng string ổn định, không dùng ordinal |
| Concurrency | Optimistic locking với `@Version` khi phù hợp |

Không dùng `float` hoặc `double` để lưu tiền.

### 13.4. Relationships

Chỉ tạo FK trong phạm vi cùng Service.

Ví dụ hợp lệ:

```text
Product
  |
  +--- ProductListing
          |
          +--- Inventory
```

Ví dụ không hợp lệ:

```text
OrderItem
   |
   +--- FK ---> Product Service Database
```

Thay vào đó, OrderItem lưu `productId` và `listingId` như external IDs.

---

## 14. Nguyên tắc kỹ thuật

### 14.1. Domain boundaries

- Mỗi Service có domain model độc lập.
- Không chia sẻ JPA Entity hoặc Repository giữa Service.
- Không tạo cross-service database relationship.
- External ID không được xem là internal aggregate relationship.

### 14.2. Data integrity

- Unique constraint cho dữ liệu định danh.
- Foreign Key cho quan hệ nội bộ.
- Check constraint cho giới hạn dữ liệu phù hợp.
- Index dựa trên query patterns.
- Optimistic locking cho cập nhật đồng thời khi cần.
- Idempotency cho các thao tác có thể retry.

### 14.3. Financial integrity

- Double-entry Ledger.
- Debit/Credit phải cân bằng theo currency.
- Posted transaction bất biến.
- Reversal/adjustment thay cho sửa bút toán.
- Webhook idempotency.
- Refund limit validation.
- Seller payable reconciliation.
- Settlement và payout audit trail.

### 14.4. Security

- Password hashing.
- Mã hóa dữ liệu nhạy cảm.
- Principle of Least Privilege.
- Secrets qua environment/configuration an toàn.
- Audit logging.
- API authorization.
- Không lưu dữ liệu thẻ thanh toán nhạy cảm nếu không có yêu cầu và giải pháp tuân thủ phù hợp.

### 14.5. Testing

Mỗi Service cần có các nhóm kiểm thử phù hợp:

- Unit tests.
- Repository/integration tests.
- Database migration tests.
- Entity/document mapping tests.
- Constraint tests.
- Business invariant tests.

Finance cần kiểm thử bổ sung: cân bằng Debit/Credit, ngăn webhook trùng, giới hạn refund, điều kiện payout, idempotency và reversal.

---

## 15. Lộ trình triển khai

Entity implementation được chia thành các task có phạm vi và tiêu chí nghiệm thu riêng:

| Task | Phạm vi |
|---|---|
| TASK-00 | Domain foundation và conventions |
| TASK-01 | Product Catalog và Listing |
| TASK-02 | Inventory và Review |
| TASK-03 | User, Identity và Seller |
| TASK-04 | Order và Cart |
| TASK-05 | Finance Payment, Refund và Commission |
| TASK-06 | Finance Wallet, Double-entry Ledger và Settlement |
| TASK-07 | Shipping và Fulfillment |
| TASK-08 | Admin, Dispute và Audit |
| TASK-09 | Chat và Notification |
| TASK-10 | Cross-service integration readiness |

### Thứ tự phụ thuộc đề xuất

```mermaid
flowchart TD
    A["TASK-00: Domain Foundation"]
    B["TASK-01: Product Catalog"]
    C["TASK-02: Inventory and Review"]
    D["TASK-03: User and Seller"]
    E["TASK-04: Order and Cart"]
    F["TASK-05: Payment, Refund and Commission"]
    G["TASK-06: Ledger and Settlement"]
    H["TASK-07: Shipping"]
    I["TASK-08: Admin"]
    J["TASK-09: Chat"]
    K["TASK-10: Integration Readiness"]

    A --> B
    A --> D
    B --> C
    B --> E
    D --> E
    E --> F
    F --> G
    E --> H
    E --> I
    E --> J
    G --> I
    H --> K
    I --> K
    J --> K
```

Thứ tự trên là kế hoạch triển khai đề xuất, không phải ràng buộc rằng mọi Service phải được deploy tuần tự.

### Tiêu chí hoàn thành một task

1. Entity/Document đúng BA và ownership.
2. Không có cross-service JPA relationship hoặc FK.
3. Money sử dụng BigDecimal và currency.
4. Timestamp tuân thủ UTC.
5. ID và enum tuân theo conventions chung.
6. Constraints và indexes được thiết kế rõ ràng.
7. Migration tạo schema/table/index và có kiểm thử.
8. Hibernate sử dụng `ddl-auto=validate`.
9. Unit/integration tests bao phủ mapping, constraints và các trạng thái nghiệp vụ quan trọng.
10. Không phá hủy database hoặc volume hiện hữu.
11. Không để lộ credential.
12. Báo cáo đầy đủ file thay đổi, migration, test result và vấn đề còn mở.

---

## 16. Tài liệu liên quan

Tài liệu chi tiết được quản lý trong `docs/`.

| Tài liệu | Nội dung |
|---|---|
| `docs/architecture/service-boundaries.md` | Ranh giới và ownership của từng Service |
| `docs/architecture/flash-sale-p0-baseline.md` | Flash Sale — invariant nghĩa B, migration, Lua/Kafka contract và kế hoạch cutover (P0; P1–P2 Product đã triển khai trên branch `flash-sale`) |
| Entity/ERD baseline | Danh sách Entity, quan hệ và ERD được duyệt |
| Database architecture | Topology, logical database và data ownership |
| Event contracts | Event schema, version và producer/consumer |
| Marketplace BA | Quy tắc nghiệp vụ Marketplace |
| Finance BA | Payment, refund, commission, ledger và settlement |
| Implementation roadmap | Task, trạng thái và acceptance criteria |

Tên và vị trí của tài liệu bổ sung phải được đối chiếu với repository trước khi tạo mới. README không thay thế BA, ERD hoặc Event Contract chi tiết.

---

## 17. Trạng thái dự án

Theo tài liệu cấu hình backend hiện có:

| Hạng mục | Trạng thái tài liệu |
|---|---|
| Sáu Microservices | Đã xác định |
| Ba database engine instances dùng chung | Đã cấu hình theo tài liệu backend |
| Logical database allocation | Đã xác định |
| Service ownership | Đã xác định |
| Finance ownership | Đã chốt: Order Service |
| Double-entry Ledger | Đã chốt ở mức định hướng kiến trúc |
| Entity inventory | Có baseline thiết kế |
| Physical ERD | Cần hoàn thiện và xác nhận |
| Entity implementation | Là giai đoạn triển khai tiếp theo |
| Database migrations | Cần triển khai và kiểm thử |
| Business logic | Theo roadmap |
| API/Event integration | Cần đặc tả và triển khai theo task |

### Các quyết định nghiệp vụ cần chốt trước khi hoàn thiện Finance

- Chart of Accounts và quy tắc posting chính thức.
- Thuế, phí payment provider và thời điểm ghi nhận doanh thu.
- Chargeback và dispute financial workflow.
- Refund policy và điều kiện hoàn tiền.
- Settlement eligibility và thời điểm Seller được rút tiền.
- Chính sách xử lý payout thất bại.

### Các miền cần làm rõ ownership

- Promotion.
- Search.
- Notification capability và ranh giới với Chat Service.

---

## Nguyên tắc triển khai

README này là tài liệu tổng quan kiến trúc cấp dự án. BA, ERD, Event Contract và các task specification là tài liệu chi tiết cho từng miền.

Khi phát hiện khác biệt giữa README, BA, ERD và source code:

1. Không tự ý thay đổi kiến trúc đã phê duyệt.
2. Ghi rõ nội dung mâu thuẫn và bằng chứng trong source.
3. Đánh giá ảnh hưởng đến dữ liệu, ownership và tương thích ngược.
4. Đề xuất phương án xử lý.
5. Chờ phê duyệt trước khi thay đổi thiết kế.

Mọi thay đổi code, migration và database phải thuộc task được giao, có review và acceptance criteria rõ ràng.

**Nguyên tắc cốt lõi: Ranh giới nghiệp vụ rõ ràng — Quyền sở hữu dữ liệu độc lập — Tính toàn vẹn tài chính — Giao dịch có khả năng truy vết.**
