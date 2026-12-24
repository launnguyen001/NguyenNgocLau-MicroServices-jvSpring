# Flash Sale — P0 Baseline & Implementation Contract (Nghĩa B)

| | |
|---|---|
| Phiên bản | 1.2 — P0 contract đã chốt; P1–P4 triển khai xong, P5 hardening còn lại |
| Ngày | 24/12/2026 |
| Tài liệu gốc | `bao_cao_thiet_ke_module_flash_sale.pdf` v1.0 (định hướng kiến trúc) |
| Branch đối chiếu | `flash-sale` @ `29ae930` + P3/P4 workspace changes |
| Phạm vi | Contract P0 và tiến độ Product P1/P2, Order P3, frontend P4, hardening P5 |

> Tài liệu này giữ contract P0 đã chốt và theo dõi implementation. Phần tiến độ bên dưới phân biệt rõ code đã có với migration, tích hợp và nghiệm thu còn lại.

---

## 1. Baseline đã xác nhận

| Hạng mục | Thực tế |
|---|---|
| Branch / trạng thái | `flash-sale`; Product P1/P2, Order P3 và UI P4 đã được nối trong workspace |
| Flyway Product | V1–**V9** đã áp dụng trên `product_service` (PostgreSQL 16, `127.0.0.1:5433`) |
| Flyway Order | V1–**V16** đã áp dụng trên `db` (MariaDB 10.11, `127.0.0.1:3307`) |
| Hạ tầng DDEV | Postgres 16, Redis 7.4 (`6379`), Kafka 3.9.1 (`9094`, auto-create topic), OpenSearch 2.19.1, Mongo 8.0 |
| Build baseline | `./backend/product-service/mvnw test` và `./backend/order-service/mvnw test` đều pass; Java 21 local, pom Spring Boot 4.2.0 / Java 17; `ddl-auto=validate` ở cả hai service |
| Code Flash Sale | Product P1/P2, Order checkout/Saga P3 và UI P4 đã triển khai; P5 hardening còn lại |
| Topic tồn tại | `inventory.reserve.command.v1`, `inventory.commit.command.v1`, `inventory.release.command.v1`, `inventory.reserve.result.v1` (KHÔNG có topic restock riêng) |

---

## 2. Quyết định kiến trúc đã chốt

1. **Flash Sale thuộc Product Service.** `flash_sales` / `flash_sale_lines` là cấu hình & nguồn tham chiếu; `registered_quantity` **không** biến động theo đơn hàng. `Inventory` + allocation ledger là nơi phản ánh số lượng giao dịch.
2. **Nghĩa B cho `on_hand` (đã chốt, thay thế mọi diễn giải nghĩa A):**
   - `on_hand` = **pool bán thường, chưa bị earmark**;
   - `allocated` = hàng đã dành cho Flash Sale, chưa bị order giữ;
   - `reserved` = hàng đang giữ cho order (nguồn từ `on_hand` hoặc `allocated`).
   - **Tồn vật lý = `on_hand + allocated + reserved`**.
   - Diễn giải luồng thời gian: **earmark `on_hand → allocated` ngay khi line được admin duyệt / campaign mở** (để đơn NORMAL không tiêu thụ hàng sale); **khi campaign `end`**, job close thu hồi đúng phần `allocated` chưa được reserve về `on_hand`. Reservation đang gắn với order không bị thu hồi.
3. **`source` là khóa chọn pool đích.** `sourceOrder` (`NORMAL` | `FLASH_SALE`) và `flashSaleLineId` (nullable) đi xuyên suốt Order → Saga → command Kafka → Product → reservation/movement → release/restock. Product **không đọc Order DB**; `source`/`line` được lưu thêm làm *local correlation record* trên `inventory_reservations` để Product tự resolve pool đích ngay cả khi được gọi từ admin/release/recovery.
4. **Tái sử dụng Saga hiện hữu** (`saga_instances`, `saga_steps`, `saga_compensation_logs`, `order_outbox`, `order_inbox`, recovery cron). **Không** tạo FlashSaleSaga hay bảng Saga riêng.
5. **Granularity allocation: theo `flash_sale_line_id`** (allocation ledger riêng), vì `inventories` chỉ `UNIQUE (sku_id)` nên một cột `allocated_quantity` đơn lẻ không phân biệt được nhiều line/campaign cùng SKU.
6. **Điều kiện hiệu lực của `CLOSED` là DB status sau close transaction thành công** (không suy chỉ từ `sale_end_at` ở thời điểm release).

---

## 3. Invariant và chuyển trạng thái pool (nghĩa B)

```
on_hand >= 0, allocated >= 0, reserved >= 0
reserved KHÔNG bị ràng buộc <= on_hand  (CHECK cũ V1 phải bỏ)
tổng allocation của một line <= registered_quantity đã duyệt
campaign CLOSED không nhận reserve mới
một reservation chỉ commit hoặc release hợp lệ một lần
```

| Sự kiện | `source` | Điều kiện | `on_hand` | `allocated` | `reserved` |
|---|---|---|---|---|---|
| Allocate campaign | — | Line APPROVED, campaign đủ điều kiện, `on_hand >= registered_quantity` | `-q` | `+q` | `0` |
| Reserve | `NORMAL` | `on_hand >= q` | `-q` | `0` | `+q` |
| Reserve | `FLASH_SALE` | campaign **ACTIVE** (DB status), line APPROVED, đúng SKU/seller, `line.allocated >= q` | `0` | `-q` | `+q` |
| **Commit** | `NORMAL` / `FLASH_SALE` | reservation ACTIVE, `reserved >= q` | **`0`** | `0` | `-q` |
| Release (ACTIVE) | `NORMAL` | reservation ACTIVE | `+q` | `0` | `-q` |
| Release (ACTIVE) | `FLASH_SALE` | campaign còn ACTIVE | `0` | `+q` | `-q` |
| Release / Restock | `FLASH_SALE` | campaign **CLOSED** hoặc reservation đã COMMITTED | `+q` | `0` | `-q` (release) / `0` (restock) |
| Close campaign | — | đến hạn, status OPEN/ACTIVE | `+dư` | `-dư` | `0` (không đụng reservation) |

**Hệ quả bắt buộc:** `commit` **chỉ giảm `reserved`, không trừ `on_hand` cho cả hai nguồn**. Đây là thay đổi hành vi của **đơn NORMAL**, không phải chỉ thêm nhánh Flash Sale: `confirm_stock.lua`, `InventoryReservationService.commitAll`, `API.md:54` và mọi test liên quan phải cập nhật đồng bộ.

**Invariant bảo toàn khi ghi movement:** với mọi sự kiện không tiêu thụ/hoàn hàng, `on_hand_delta + allocated_delta + reserved_delta = 0`; chỉ `COMMIT` có tổng `-q` và `RESTOCK`/`RECEIPT` có tổng `+q`.

---

## 4. Mô hình dữ liệu & migration dự kiến

### 4.1. Product Service — `V10__flash_sale_and_allocation.sql` (PostgreSQL, không sửa V1–V9)

| Đối tượng | Định nghĩa dự kiến |
|---|---|
| `flash_sales` | `id UUID PK`, `name`, `status` (`DRAFT/OPEN/ACTIVE/CLOSED`), `registration_start_at`, `registration_end_at`, `sale_start_at`, `sale_end_at`, `closed_at`, `created_at`, `updated_at` |
| `flash_sale_lines` | `id UUID PK`, `flash_sale_id FK`, `seller_id UUID`, `sku_id UUID FK skus(id)`, `registered_quantity BIGINT > 0`, `sale_price DECIMAL(19,4)`, `currency`, `status` (`PENDING/APPROVED/REJECTED/CLOSED`), `approved_at`, timestamps; `UNIQUE (flash_sale_id, seller_id, sku_id)` |
| `flash_sale_allocations` | `id UUID PK`, `line_id UUID UNIQUE FK flash_sale_lines(id)`, `inventory_id UUID FK inventories(id)`, `allocated_quantity BIGINT >= 0`, `version BIGINT >= 0`, timestamps |
| `inventories` (mở rộng) | thêm `allocated_quantity BIGINT NOT NULL DEFAULT 0`; **DROP** `ck_inventories_reserved_not_over_on_hand`; thêm `ck_inventories_allocated_non_negative`; giữ `sku_id UNIQUE`, `version` |
| `inventory_reservations` (mở rộng) | thêm `source_order VARCHAR(16) NOT NULL DEFAULT 'NORMAL' CHECK (source_order IN ('NORMAL','FLASH_SALE'))`, `flash_sale_line_id UUID NULL`; giữ `idempotency_key UNIQUE`, không có `expires_at` (V9) |
| `inventory_movements` (mở rộng) | thêm `allocated_delta BIGINT NOT NULL DEFAULT 0`, `flash_sale_line_id UUID NULL`, `campaign_id UUID NULL`; mở rộng CHECK `movement_type` thêm `ALLOCATE`, `CAMPAIGN_CLOSE`; giữ `RECEIPT, ADJUSTMENT, RESERVE, RELEASE, COMMIT, RESTOCK, RETURN`, trigger append-only V1 |

### 4.2. Order Service — `V17__flash_sale_order_source.sql` (MariaDB, không sửa V1–V16)

| Bảng | Cột mới |
|---|---|
| `master_orders` | Không bắt buộc (master không có items; nguồn được xác định ở seller order/item) |
| `customer_orders` | `source_order VARCHAR(16) NOT NULL DEFAULT 'NORMAL'` (+ CHECK) |
| `order_items` | `flash_sale_line_id BINARY(16) NULL`, `flash_sale_sale_price DECIMAL(19,4) NULL`, `flash_sale_campaign_id BINARY(16) NULL` |
| `cart_items` (V18) | `flash_sale_line_id BINARY(16) NOT NULL` (zero UUID sentinel cho NORMAL); unique `(customer_id, sku_id, flash_sale_line_id)` để giữ NORMAL và nhiều Flash Sale line cùng SKU riêng biệt |
| `saga_steps` | `source_order VARCHAR(16) NOT NULL DEFAULT 'NORMAL'`, `flash_sale_line_id BINARY(16) NULL` (bắt buộc để `CheckoutSagaRecoveryService` dựng lại command đúng pool) |
| `order_cancellation_saga_steps` | `source_order`, `flash_sale_line_id` (bảng JDBC từ V14) |
| `seller_confirmation_sagas` | `command_payload JSON` đã lưu sẵn payload → chỉ cần payload producer mang thêm field |

> `spring.jpa.hibernate.ddl-auto=validate` ở cả hai service → mọi cột mới phải có migration + cập nhật entity tương ứng. Migration Order dùng cú pháp MariaDB, migration Product dùng cú pháp PostgreSQL.

---

## 5. Inventory movement ledger (hợp đồng ghi sổ)

| Movement type | `on_hand_delta` | `allocated_delta` | `reserved_delta` | Tham chiếu |
|---|---|---|---|---|
| `ALLOCATE` | `-q` | `+q` | `0` | `campaign_id`, `flash_sale_line_id`, idempotency `allocate:{lineId}` |
| `RESERVE` (NORMAL) | `-q` | `0` | `+q` | `order_id`, `reservation_id`, idempotency `reserve:{idempotencyKey}` |
| `RESERVE` (FLASH) | `0` | `-q` | `+q` | + `flash_sale_line_id`, `campaign_id` |
| `COMMIT` | `0` | `0` | `-q` | `reservation_id`, `order_id` |
| `RELEASE` (NORMAL / FLASH CLOSED) | `+q` | `0` | `-q` | `reservation_id`, `source_order`, `flash_sale_line_id` |
| `RELEASE` (FLASH ACTIVE) | `0` | `+q` | `-q` | như trên |
| `CAMPAIGN_CLOSE` | `+dư` | `-dư` | `0` | `campaign_id`, `flash_sale_line_id`, idempotency `campaign-close:{campaignId}:{lineId}` |
| `RESTOCK` (sau COMMITTED) | `+q` | `0` | `0` | `reservation_id`, `order_id`, `source_order`, `flash_sale_line_id` |
| `ADJUSTMENT` / `RECEIPT` | `+/-q` | `0` | `0` | `idempotency_key` (đã có) |

**Lỗ hổng hiện hữu cần sửa:** `InventoryReservationService.recordMovement` hiện **không set `idempotencyKey`** → partial unique index `ux_inventory_movements_idempotency_key` (V1) không chặn movement trùng. Mọi movement mới phải mang idempotency/correlation key.

---

## 6. Redis / Lua contract

`product-service/API.md:54` và comment trong `reserve_stock.lua` xác nhận: **PostgreSQL là nguồn sự thật; Redis là bản shadow có kiểm tra version**.

### Key
```
product:inventory:{inventoryId}:stock        = { on_hand, allocated, reserved, version }   (không TTL)
product:flash-allocation:{lineId}:allocation = { allocated, version }
```
Hai key phải nằm trong **cùng 1 Lua script** cho thao tác Flash Sale (dùng hash tag `{inventoryId}` nếu sau này lên Redis Cluster).

### Cơ chế version/rebuild (giữ nguyên)
Mọi script nhận `ARGV`: `expectedVersion` (từ row Postgres đã `PESSIMISTIC_WRITE`), các counter đã lock, `quantity`, `sourceOrder`, cờ `campaignActive`/`campaignClosed`, và `expectedLineVersion` + `lineAllocated` khi là FLASH. Nếu `HGET version != expectedVersion` → **rebuild hash từ giá trị DB** rồi mới áp dụng delta, tăng `version`. Đây là compensating path khi DB rollback sau Lua thành công; **không** xem Redis là authority.

### Scripts
| Script | Hành vi nghĩa B |
|---|---|
| `reserve_stock.lua` (sửa) | NORMAL: `on_hand >= q` → `on_hand -= q; reserved += q`; FLASH: `line.allocated >= q` và `campaignActive` → `line.allocated -= q; allocated -= q; reserved += q` |
| `confirm_stock.lua` (sửa) | `reserved >= q` → **`reserved -= q` (BỎ `on_hand -= q`)**; tăng `version` |
| `release_stock.lua` (sửa) | NORMAL → `reserved -= q; on_hand += q`; FLASH ACTIVE → `reserved -= q; allocated += q; line.allocated += q`; FLASH CLOSED → `reserved -= q; on_hand += q` |
| `restock_committed.lua` (giữ) | `on_hand += q` (giờ `on_hand` là normal pool) |
| `allocate_stock.lua` (mới) | `on_hand >= q` → `on_hand -= q; allocated += q; line.allocated += q` |
| `close_campaign_stock.lua` (mới, idempotent) | `on_hand += dư; allocated -= dư; line.allocated = 0`, chỉ khi campaign chuyển `CLOSED` trong cùng transaction |

`InventoryLuaConfig` đăng ký thêm 2 `DefaultRedisScript<Long>`. `InventoryService.adjust` phải tăng `version` và đưa `allocated` vào ARGV rebuild (hiện `adjust` ghi DB không đụng Redis).

---

## 7. Hợp đồng Kafka & Order/Saga

### Topic thực tế (đối chiếu PDF mục 6)

| PDF dự kiến | Topic/code thực tế | Ghi chú |
|---|---|---|
| `inventory.reserve.command.v1` | `inventory.reserve.command.v1` | Thêm `sourceOrder`, `flashSaleLineId` |
| `inventory.reservation.result.v1` *(hoặc topic hiện hữu)* | **`inventory.reserve.result.v1`** | Dùng chung cho `action = RESERVE/COMMIT/RELEASE` |
| `inventory.commit.command.v1` | `inventory.commit.command.v1` | Thêm `sourceOrder` (+ line reference nếu cần) |
| `inventory.release.command.v1` | `inventory.release.command.v1` | Thêm `sourceOrder`, `flashSaleLineId`, `releaseReason`; **đây cũng là đường restock** (Product tự sinh movement `RESTOCK` nếu reservation `COMMITTED`) |
| `inventory.restock command/event` | **Không có topic riêng** | `CheckoutClients.restock` hiện unused; không tạo topic mới |

Payload mở rộng (tương thích ngược, mặc định `NORMAL` / `null`):
- Reserve: `commandId, sagaId, masterOrderId, sellerOrderId, inventoryId, skuId, quantity, idempotencyKey, sourceOrder, flashSaleLineId`.
- Release: `commandId, sagaId, masterOrderId, sellerOrderId, skuId, reservationId, sourceOrder, flashSaleLineId, releaseReason`.
- Result: giữ `action, commandId, sagaId, masterOrderId, sellerOrderId, skuId, success, reservationId(s), reservationStatuses, failureCode, failureReason`; nên echo `sourceOrder`, `flashSaleLineId` để quan sát/đối chiếu.

### Điểm phát lệnh phải đồng bộ (6 nơi)
1. `CheckoutSagaApplicationService` → `inventory.reserve.command.v1`
2. `SellerConfirmationSagaService` → `inventory.commit.command.v1`
3. `CheckoutSagaResultService.enqueueRelease` → `inventory.release.command.v1`
4. `CheckoutSagaRecoveryService.recover` → `inventory.release.command.v1` (**dựng payload chỉ từ `saga_steps`/`saga_instances`**)
5. `OrderCancellationSagaService.enqueueRelease` → `inventory.release.command.v1` (bao gồm đường `shipment.status.v1` → cancellation saga)
6. Adapter `POST /api/v1/orders` (request tương thích cũ, nhưng chuyển vào Checkout Saga) + `POST /api/v1/inventory-reservations/{id}/release` của Admin

### Checkout, định danh & giá
- `CheckoutSagaApplicationService` hiện **gộp số lượng theo `skuId`** (`TreeMap`), `order_items.id = named(sellerOrderId + ":item:" + skuId)`, `stepKey = sellerOrderId + ":" + skuId`, `idempotencyKey = "saga-reserve:" + commandId`. Để hỗ trợ nhiều line cùng SKU phải đưa `flashSaleLineId` vào khóa định danh và idempotency.
- `unitPrice` hiện lấy cứng từ `sku.price()`; `declaredValueVnd` của shipping quote phải khớp `group.subtotal()`. Checkout FLASH cần lấy `sale_price` từ Product (`flash_sale_lines`), validate ACTIVE/approved/SKU-seller/số lượng, snapshot giá + line + campaign vào `order_items`, và **tính lại/validate shipping quote** theo subtotal Flash Sale. Không tính lại giá lịch sử từ campaign sau checkout.
- `/api/v1/checkouts/**` chỉ nằm dưới `.anyRequest().authenticated()` → `sourceOrder`/`flashSaleLineId` từ client **phải bị validate server-side**, không tin trực tiếp.
- `ChatNotificationEventConsumer` chỉ xử lý `product.*.*.v1` khi envelope có `recipient`; nếu phát lifecycle event cần tuân envelope này.

---

## 8. Concurrency, idempotency & close job

- **Thứ tự lock thống nhất** trên mọi thao tác ghi: `campaign → flash_sale_line / allocation → inventory → reservation` (`PESSIMISTIC_WRITE` / `FOR UPDATE`), tránh deadlock giữa `reserve` và `close`.
- **Reserve vs close:** reserve kiểm tra `campaign.status = ACTIVE` **dưới lock**; close thực hiện `UPDATE flash_sales SET status='CLOSED' WHERE id=? AND status IN ('OPEN','ACTIVE')` trong cùng transaction thu hồi allocated → reserve sau close bị từ chối, không mất hàng.
- **Close job (Product Service, `@Scheduled`):** batch theo campaign đến hạn, idempotent theo DB status + idempotency key movement `campaign-close:{campaignId}:{lineId}`; worker crash giữa chừng rollback transaction nên chạy lại không hoàn kho hai lần; **không đụng `reserved`**. Có metric/log/retry & theo dõi reconciliation.
- **Release/Restock:** quyết định pool đích từ `source_order` + `flash_sale_line_id` lưu trên `inventory_reservations` và trạng thái campaign tại thời điểm xử lý; reservation đã `COMMITTED` → `RESTOCK` thay vì `RELEASE`.

---

## 9. Cutover dữ liệu & triển khai (bắt buộc cho nghĩa B)

Vì nghĩa B đổi định nghĩa `on_hand`, **không thể chỉ chạy migration thêm cột**:

1. Trong `V10`, **DROP CHECK `ck_inventories_reserved_not_over_on_hand` trước**, sau đó backfill:
   ```sql
   ALTER TABLE inventories ADD COLUMN allocated_quantity BIGINT NOT NULL DEFAULT 0;
   ALTER TABLE inventories DROP CONSTRAINT ck_inventories_reserved_not_over_on_hand;
   UPDATE inventories
      SET on_hand_quantity = on_hand_quantity - reserved_quantity,
          version = version + 1;
   ALTER TABLE inventories ADD CONSTRAINT ck_inventories_allocated_non_negative
       CHECK (allocated_quantity >= 0);
   ```
   (`on_hand_old = tổng vật lý`, `reserved_old ⊂ on_hand_old` → `on_hand_new >= 0`.)
2. **Invalidate/rebuild toàn bộ Redis stock key** tại thời điểm cutover (`on_hand, allocated=0, reserved, version` lấy từ DB), nếu không Lua sẽ dùng `on_hand` cũ = tổng vật lý.
3. Lưu mốc cutover: movement `COMMIT` lịch sử có `on_hand_delta = -q` (nghĩa cũ) và là append-only, **không sửa**; movement sau mốc tuân bảng mục 5.
4. **Deploy đồng bộ Product + Order** (hoặc feature flag/c stop-the-world): Product mới + Order cũ (hoặc ngược lại) sẽ lệch công thức commit ngay lập tức.

---

## 10. Các khoảng trống baseline cần xử lý trong P1–P5

| Phát hiện | File/tham chiếu | Hành động |
|---|---|---|
| `on_hand` = tổng vật lý, CHECK `reserved <= on_hand`, `confirm_stock.lua` trừ cả hai | `V1__product_catalog_and_seller_listings.sql`, `confirm_stock.lua`, `API.md:54` | Đổi theo nghĩa B + backfill mục 9 |
| Product consumer không có inbox; outbox insert ngoài transaction reservation | `InventoryReservationCommandConsumer`, `ProductDomainEventOutbox` | Thêm inbox/transactional outbox để duplicate result không phát sinh (test #11) |
| `recordMovement` không set `idempotencyKey` | `InventoryReservationService.java` | Set idempotency/correlation cho mọi movement |
| `InventoryService.adjust` không sync Redis | `InventoryService.java` | Đưa `allocated` + `version` vào rebuild path |
| Không có TTL reservation (V9) và không expiry sweeper | `V9__remove_order_reservation_ttl.sql` | Giữ nguyên; Flash Sale hold chỉ thu hồi qua Saga cancellation/recovery |
| Trước đây có hai luồng tạo đơn, trong đó legacy reserve trực tiếp và không điền đủ snapshot V16 | `OrderApplicationService`, `CheckoutSagaApplicationService`, `V16` | Đã xóa logic create/reserve trực tiếp; `/api/v1/orders` chuyển vào Checkout Saga |
| `AdminOutboxTelemetryController` có `@PreAuthorize` nhưng service không bật `@EnableMethodSecurity` | `ProductSecurityConfig` | Thêm rule `/api/v1/admin/outbox/**` → `ROLE_ADMIN` |
| RBAC chưa có permission Flash Sale | `user-service/V2__seed_demo_users_profiles_and_rbac.sql` | Migration permission mới nếu dùng granular guard |
| Frontend chưa có màn hình campaign; nav admin/seller hardcoded | `frontend/src/app`, `admin-shell.js`, `seller-shell.js` | P4 xây mới + cập nhật sidebar |

---

## 11. Quyết định mặc định đã chốt cho P3 (24/12/2026)

Các mặc định dưới đây đã chốt để triển khai P3 mà không chặn luồng Order hiện hữu.

1. **Quyền sở hữu API & giới hạn:** giữ nguyên phân quyền đã cài trong P1/P2 — admin tạo/mở/kích hoạt/đóng campaign và duyệt/từ chối line; seller đăng ký đúng 1 line/SKU/campaign khi `OPEN` (`UNIQUE (flash_sale_id, seller_id, sku_id)`); public chỉ đọc. **Sau khi line `APPROVED` (đã phát sinh allocation) không sửa/hủy line**, chỉ admin đóng campaign để thu hồi phần `allocated` dư. Giới hạn số campaign/line và `registeredQuantity` để cấu hình ở P5 (không khóa cứng trong P3).
2. **Nhiều flash line cùng SKU trong 1 checkout: cho phép.** Khóa định danh của nhánh FLASH là `(sellerOrderId, flashSaleLineId)` thay vì chỉ `skuId`: `stepKey`, `order_items.id` (named UUID) và `idempotencyKey` đều đưa `flashSaleLineId` vào. Hai item cùng 1 line trong cùng checkout được gộp số lượng trước khi validate/gửi reserve; nhánh NORMAL vẫn gộp theo `skuId` như cũ.
3. **Mọi đơn tạo qua Saga.** `POST /api/v1/checkouts` là API chuẩn hỗ trợ nhiều seller; `POST /api/v1/orders` giữ request cũ làm adapter một seller/một quote và chuyển vào cùng Checkout Saga. Cả hai chấp nhận line thường và Flash Sale; client không thể đặt source độc lập với line ID. Adapter cũ có thể được gỡ sau khi client chuyển hết, nhưng không được khôi phục đường tạo đơn/reserve trực tiếp.
4. **Giá, shipping quote & hiển thị tồn:** `unitPrice` FLASH lấy từ `salePrice` trả về bởi `POST /api/v1/flash-sale/lines/validate` của Product (server-side, không tin giá client), snapshot vào `order_items.flash_sale_sale_price` và không bao giờ tính lại từ campaign sau checkout. `group.subtotal()` dùng giá Flash Sale; **`declaredValueVnd` của shipping quote phải khớp subtotal mới**, nếu lệch thì từ chối checkout (409) để client lấy lại quote. Tồn hiển thị cho customer là `availableQuantity` trong allocation ledger của line (ledger đã giảm khi reserve và tăng lại khi release còn ACTIVE), **không** dùng `registered_quantity` và không đưa vào OpenSearch.
5. **Cutover & lifecycle event:** deploy đồng bộ Product + Order trong một đợt (stop-the-world ngắn / feature flag), invalidate toàn bộ `product:inventory:{*}:stock` rồi rebuild từ DB tại mốc cutover; không sửa movement lịch sử. **Không phát Flash Sale lifecycle event mới ở P3** (tránh mở rộng envelope `recipient` của `chat-service`); cân nhắc lại ở P5 nếu có yêu cầu thông báo campaign.

---

## 12. Bộ test nghiệm thu tối thiểu (mở rộng từ PDF mục 10)

1. Seller đăng ký line → admin approve → `on_hand -= q`, `allocated += q`, `line.allocated = q`, `registered_quantity` **không đổi**; movement `ALLOCATE` đúng delta.
2. Reserve NORMAL chỉ lấy từ `on_hand`, **không** lấy `allocated`.
3. Reserve FLASH chỉ lấy đúng `line.allocated` của campaign ACTIVE, không vượt `registered_quantity`.
4. **Commit NORMAL và FLASH chỉ giảm `reserved`, KHÔNG trừ `on_hand`**; tổng tồn vật lý giảm đúng `q`, không double-decrement.
5. Release FLASH khi ACTIVE → `reserved → allocated` (đúng line).
6. Release FLASH sau CLOSED → `reserved → on_hand`.
7. Close scheduler chỉ thu hồi `allocated` dư; `reserved` tồn tại và release/restock được sau close; chạy lặp/worker crash không hoàn kho hai lần.
8. Race reserve vs close không cho reserve sau CLOSED, không mất hàng.
9. Order multi-seller checkout thất bại một nhánh → compensation trả đúng pool theo source; mọi đường cancel (user/seller/admin/shipping) giữ source context.
10. Kafka retry/replay/recovery + Redis/DB partial failure → không reservation/movement trùng, DB↔Redis reconcile được bằng version rebuild, không oversell.
11. **Invariant bảo toàn movement:** mọi movement phi tiêu thụ có `on_hand_delta + allocated_delta + reserved_delta = 0`; COMMIT `-q`, RESTOCK/RECEIPT `+q`.
12. **Backfill cutover:** sau `V10`, `on_hand_new + reserved_old = on_hand_old`, `allocated = 0`, Redis khớp DB.

---

## 13. Lộ trình (theo PDF mục 9, cập nhật cho nghĩa B)

| Giai đoạn | Nội dung | Điều kiện hoàn tất |
|---|---|---|
| **P0** | Tài liệu này + chốt mục 11 | Invariant, migration, Lua, event contract, cutover được thống nhất |
| **P1** | Product `V10` (kèm backfill), entity/repository/lock, movement types | Migration sạch trên DB mới **và** upgrade DB hiện hữu; Redis rebuild khớp |
| **P2** | Registration/approval/allocation, reserve/commit/release/restock source-aware, close scheduler, Lua mới | 12 test mục 12 pass cho Product |
| **P3** | Order `V17`, source-aware checkout/Saga/compensation, server price validation | Checkout, confirmation, release, retry/recovery đều giữ đúng source và line |
| **P4** | Admin/Seller/Customer UI + cart persistence `V18` | Campaign, line registration, approval, Flash Sale checkout sử dụng API P1–P3; cart phân biệt line cùng SKU |
| **P5** | Retry/race/cutover hardening và nghiệm thu | Không oversell, double decrement/restock hoặc mất reservation |

### Tiến độ trên branch `flash-sale` (cập nhật 24/12/2026)

- **P1 Product xong:** `V10__flash_sale_and_allocation.sql` (kèm backfill nghĩa B, CHECK mới, `product_command_inbox`), entity/DTO/mapper nghĩa B, 6 Lua script, `InventoryMovementRecorder` gắn `idempotencyKey`, inbox trong `InventoryReservationCommandConsumer`, rule `/api/v1/admin/outbox/**` → `ROLE_ADMIN`.
- **P2 Product xong (module `com.example.product_services.flash_sale`):** campaign lifecycle, đăng ký/duyệt/từ chối line, allocate khi approve, `validateLineForOrder`, reserve/commit/release/restock source-aware theo lock order `campaign → line → allocation → inventory`, `FlashSaleCloseScheduler`, RBAC Flash Sale, `API.md` cập nhật nghĩa B.
- **Đã kiểm chứng:** `./mvnw test` toàn bộ `product-service` pass trên DB DDEV đã áp `V10`; `FlashSaleMeaningBIntegrationTest` phủ test #1, #2, #4, #5, #6, #7 (close idempotent), #10 (inbox + Redis version rebuild), #11 (movement conservation). Chưa phủ: #3, #8 (race reserve/close), #9 (Order Saga/compensation), #12 (backfill trên DB upgrade thật).
- **P3 Order hoàn tất về code:** V17 và entity snapshots; checkout tách item bằng `(skuId, flashSaleLineId)`, validate sale price server-side, so shipping `declaredValueVnd` với subtotal thật, và đưa source/line vào reserve. Commit, checkout compensation, recovery và per-order cancellation mang source context. Cả `/api/v1/checkouts` và compatibility `/api/v1/orders` đều vào Checkout Saga; endpoint tương thích hỗ trợ cả line thường và Flash Sale. Order compile đã pass; V17 đã được apply trên DB local.
- **P4 hoàn tất về code:** V18 làm cart phân biệt NORMAL và từng Flash Sale line cùng SKU; cart/checkout truyền line ID, kiểm tra active/available, dùng sale price cho quote; có trang customer, seller và admin, cùng navigation. Order/Product clean compile và Frontend production build đều pass.
- **Order snapshot response:** customer, seller và admin order responses trả thêm campaign ID, line ID và giá Flash Sale đã snapshot trên từng item.
- **P5 còn lại:** race reserve/close, Kafka replay/recovery, DB↔Redis partial failure và cutover cần nghiệm thu tích hợp. V18 cũng đã apply trên DB local. Deploy đồng bộ Product + Order là điều kiện bắt buộc trước khi bật nghĩa B.
