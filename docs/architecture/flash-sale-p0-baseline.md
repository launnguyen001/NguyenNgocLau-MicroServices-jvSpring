# Flash Sale — P0 Baseline & Implementation Contract (Nghĩa B)

| | |
|---|---|
| Phiên bản | 1.0 — Chốt invariant P0, **chưa triển khai code** |
| Ngày | 24/12/2026 |
| Tài liệu gốc | `bao_cao_thiet_ke_module_flash_sale.pdf` v1.0 (định hướng kiến trúc) |
| Branch đối chiếu | `main` @ `93de0e9` (`origin/main`) |
| Phạm vi | Đối chiếu thiết kế với baseline thực tế của `product-service`, `order-service`, hạ tầng DDEV; khóa contract trước P1 |

> Tài liệu này là kết quả **P0 – Audit baseline**. Nó ghi lại quyết định invariant đã chốt và các hợp đồng dữ liệu/Lua/Kafka phải tuân thủ khi bắt đầu code. Không khẳng định thành phần nào đã được triển khai.

---

## 1. Baseline đã xác nhận

| Hạng mục | Thực tế |
|---|---|
| Branch / trạng thái | `main`, sạch (chỉ `.vscode/settings.json` sửa và file PDF untracked) |
| Flyway Product | V1–**V9** đã áp dụng trên `product_service` (PostgreSQL 16, `127.0.0.1:5433`) |
| Flyway Order | V1–**V16** đã áp dụng trên `db` (MariaDB 10.11, `127.0.0.1:3307`) |
| Hạ tầng DDEV | Postgres 16, Redis 7.4 (`6379`), Kafka 3.9.1 (`9094`, auto-create topic), OpenSearch 2.19.1, Mongo 8.0 |
| Build baseline | `./backend/product-service/mvnw test` và `./backend/order-service/mvnw test` đều pass; Java 21 local, pom Spring Boot 4.2.0 / Java 17; `ddl-auto=validate` ở cả hai service |
| Code Flash Sale | **Chưa có** (repo-wide chỉ có `README.md:148` nhắc "flash-sale counter") |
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
6. `OrderApplicationService` (legacy `/api/v1/orders`, REST thuần) + `POST /api/v1/inventory-reservations/{id}/release` của Admin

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
| Hai luồng tạo đơn song song; Saga checkout chưa điền `product_id/brand_id/category_id` dù V16 đã thêm | `OrderApplicationService`, `CheckoutSagaApplicationService`, `V16` | Đồng bộ cả hai luồng hoặc khóa legacy |
| `AdminOutboxTelemetryController` có `@PreAuthorize` nhưng service không bật `@EnableMethodSecurity` | `ProductSecurityConfig` | Thêm rule `/api/v1/admin/outbox/**` → `ROLE_ADMIN` |
| RBAC chưa có permission Flash Sale | `user-service/V2__seed_demo_users_profiles_and_rbac.sql` | Migration permission mới nếu dùng granular guard |
| Frontend chưa có màn hình campaign; nav admin/seller hardcoded | `frontend/src/app`, `admin-shell.js`, `seller-shell.js` | P4 xây mới + cập nhật sidebar |

---

## 11. Quyết định còn mở (phải chốt trước code)

1. Quyền sở hữu API:_admin_ tạo/sửa/duyệt campaign, seller đăng ký line, giới hạn số campaign/line, chính sách sửa/hủy line sau khi allocation phát sinh.
2. Có cho phép **nhiều flash line cùng SKU trong cùng checkout** hay không (quyết định đổi `stepKey`/`order_items.id` như mục 7).
3. Legacy `/api/v1/orders`: dẹp, hay đồng bộ `source`/pricing vào cả hai luồng.
4. Nguồn giá Flash Sale & tái tính shipping quote (`declaredValueVnd`); chính sách hiển thị tồn khả dụng theo line cho customer (`line.allocated - reserved` của line, **không** dùng `registered_quantity`).
5. Chiến lược cutover deploy đồng bộ (mục 9) và có phát `flash sale lifecycle event` hay không (nếu có: topic + envelope `recipient` cho `chat-service`).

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

### Tiến độ trên branch `flash-sale` (cập nhật 24/12/2026)

- **P1 Product xong:** `V10__flash_sale_and_allocation.sql` (kèm backfill nghĩa B, CHECK mới, `product_command_inbox`), entity/DTO/mapper nghĩa B, 6 Lua script, `InventoryMovementRecorder` gắn `idempotencyKey`, inbox trong `InventoryReservationCommandConsumer`, rule `/api/v1/admin/outbox/**` → `ROLE_ADMIN`.
- **P2 Product xong (module `com.example.product_services.flash_sale`):** campaign lifecycle, đăng ký/duyệt/từ chối line, allocate khi approve, `validateLineForOrder`, reserve/commit/release/restock source-aware theo lock order `campaign → line → allocation → inventory`, `FlashSaleCloseScheduler`, RBAC Flash Sale, `API.md` cập nhật nghĩa B.
- **Đã kiểm chứng:** `./mvnw test` toàn bộ `product-service` pass trên DB DDEV đã áp `V10`; `FlashSaleMeaningBIntegrationTest` phủ test #1, #2, #4, #5, #6, #7 (close idempotent), #10 (inbox + Redis version rebuild), #11 (movement conservation). Chưa phủ: #3, #8 (race reserve/close), #9 (Order Saga/compensation), #12 (backfill trên DB upgrade thật).
- **Chưa làm:** mục 11 (5 quyết định mở), P3 Order `V17`, P4 frontend, P5 concurrency/cutover drill. Deploy đồng bộ Product + Order là điều kiện bắt buộc trước khi bật nghĩa B.
| **P3** | Order `V17`, `source_order`, line reference, price snapshot, checkout validation, Saga payload/recovery | NORMAL + FLASH dùng chung Saga; compensation/rollback đúng pool |
| **P4** | API Seller/Admin/Customer + frontend Next.js 16 | Role/ownership/pagination, UI khớp API |
| **P5** | Concurrency, idempotency, close-vs-reserve, Redis/DB failure, Kafka replay, cutover drill | Không oversell, không double decrement/restock, không mất reservation |
