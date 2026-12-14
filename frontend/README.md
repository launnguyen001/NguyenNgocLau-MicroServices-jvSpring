# NNL Marketplace — Frontend

Giao diện Next.js (App Router, JavaScript, Tailwind CSS) cho hệ thống marketplace
đa nhà bán. Frontend gọi User, Product, Order và Shipping Service thông qua rewrite proxy của Next.js, không cần cấu hình CORS ở backend.

## Công nghệ

- Next.js `16.5.1` (App Router, Turbopack)
- React `19.3.1`
- Tailwind CSS `4.3.3`
- ESLint (`eslint-config-next`)
- JavaScript thuần, không dùng TypeScript

## Yêu cầu

- Node.js 20+ và npm
- User Service chạy ở `http://127.0.0.1:8082`
- Product Service chạy ở `http://127.0.0.1:8081`
- Shipping Service chạy ở `http://127.0.0.1:8083`
- Order Service chạy ở `http://127.0.0.1:8085`
- PostgreSQL / Redis / OpenSearch / MongoDB theo hướng dẫn của từng backend

## Cài đặt

```bash
cd frontend
npm install
```

Tạo file `.env.local` nếu backend không chạy ở cổng mặc định:

```bash
cp .env.example .env.local
```

```dotenv
USER_SERVICE_URL=http://127.0.0.1:8082
PRODUCT_SERVICE_URL=http://127.0.0.1:8081
SHIPPING_SERVICE_URL=http://127.0.0.1:8083
ORDER_SERVICE_URL=http://127.0.0.1:8085
```

## Chạy backend

Từ thư mục gốc dự án, khởi động hạ tầng (DDEV) và chạy từng service:

```bash
ddev start

# Terminal 1 — Product Service (:8081)
cd backend/product-service
./mvnw spring-boot:run

# Terminal 2 — User Service (:8082)
cd backend/user-service
./mvnw spring-boot:run

# Terminal 3 — Shipping Service (:8083)
cd backend/shipping-service
./mvnw spring-boot:run

# Terminal 4 — Order Service (:8085)
cd backend/order-service
./mvnw spring-boot:run
```

Kiểm tra nhanh:

```bash
curl http://127.0.0.1:8081/actuator/health
curl http://127.0.0.1:8082/actuator/health
```

## Chạy frontend

```bash
cd frontend
npm run dev
```

Mở <http://localhost:3000>.

Các script khác:

```bash
npm run lint    # ESLint
npm run build   # Production build
npm run start   # Chạy bản build production
```

## Proxy API

`next.config.mjs` cấu hình rewrite để tránh CORS:

| Đường dẫn frontend | Đích backend |
|---|---|
| `/api/user/*` | `USER_SERVICE_URL/api/v1/*` |
| `/api/product/*` | `PRODUCT_SERVICE_URL/api/v1/*` |
| `/api/order/*` | `ORDER_SERVICE_URL/api/v1/*` |
| `/api/shipping/*` | `SHIPPING_SERVICE_URL/api/v1/*` |
| `/health/user` | `USER_SERVICE_URL/actuator/health` |
| `/health/product` | `PRODUCT_SERVICE_URL/api/v1/products?size=1` (public probe) |
| `/health/order` | `ORDER_SERVICE_URL/actuator/health` |
| `/health/shipping` | `SHIPPING_SERVICE_URL/actuator/health` |

`api.js` tự gắn `Authorization: Bearer <token>` cho mọi request (trừ login).
Khi gặp `401`, frontend phát sự kiện `marketplace:unauthorized` và tự đăng xuất.

## Đăng nhập và phân quyền

- JWT được lưu ở `localStorage` với key `nnl-marketplace.auth`.
- Payload JWT được giải mã để lấy `user_id`, `email`, `roles`, `authorities`.
- Khu vực `/admin/*` yêu cầu role `ADMIN`; tài khoản không phải admin sẽ thấy
  màn hình từ chối truy cập.
- Khu vực `/seller/*` yêu cầu đăng nhập và tài khoản phải là thành viên đang
  hoạt động của ít nhất một nhà bán. Seller chưa có membership sẽ thấy hướng dẫn
  liên hệ quản trị viên.
- Sau khi đăng nhập, admin được chuyển tới `/admin`, seller tới `/seller`, khách
  hàng tới `/account` (trừ khi có tham số `?next=`).
- Đây là mô hình dành cho môi trường phát triển. Khi triển khai thật, nên dùng
  cookie `HttpOnly` và backend authorization đầy đủ.

### Tài khoản demo

Các tài khoản này được seed bởi User Service
(`V2__seed_demo_users_profiles_and_rbac.sql`):

| Vai trò | Email | Mật khẩu |
|---|---|---|
| Admin | `admin@example.test` | `demo-admin-123` |
| Customer | `customer@example.test` | `demo-customer-123` |
| Seller | `seller@example.test` | `demo-seller-123` |

## Phạm vi giao diện

### Cửa hàng (client)

| Route | Chức năng |
|---|---|
| `/` | Trang chủ, sản phẩm nổi bật, danh mục, thương hiệu |
| `/products` | Tìm kiếm, lọc theo danh mục/thương hiệu, sắp xếp, phân trang |
| `/products/[id]` | Chi tiết sản phẩm, listing, media, highlight, SKU, đánh giá |
| `/login` | Đăng nhập JWT, chọn nhanh tài khoản demo |
| `/account` | Hồ sơ, cập nhật tài khoản, CRUD địa chỉ |
| `/cart` | Giỏ hàng lưu DB theo tài khoản, cập nhật số lượng, xóa SKU |
| `/checkout` | Tạo đơn theo từng seller + kho xuất hàng, báo giá GHN dev, chọn địa chỉ nhận |
| `/account/orders` | Lịch sử đơn, trạng thái vận chuyển, hủy đơn khi còn hợp lệ |

Tìm kiếm dùng `/products/search?q=...` (OpenSearch). Nếu OpenSearch chưa sẵn
sàng (HTTP 503), UI tự fallback sang `/products` và lọc phía client.

### Quản trị (admin)

| Route | Chức năng |
|---|---|
| `/admin` | Dashboard số liệu, quick actions, trạng thái kết nối service |
| `/admin/moderation` | Duyệt Brand, Category, Review và ghi lý do từ chối |
| `/admin/orders` | Theo dõi toàn bộ đơn hàng và shipment |
| `/admin/products` | CRUD sản phẩm, tìm kiếm, duyệt/từ chối sản phẩm, liên kết brand/category |
| `/admin/brands` | CRUD thương hiệu; duyệt/từ chối trong hàng chờ moderation |
| `/admin/categories` | CRUD danh mục (kể cả danh mục cha); duyệt/từ chối trong hàng chờ moderation |
| `/admin/listings` | Danh sách, CRUD và duyệt/từ chối listing |
| `/admin/listings/[id]` | Chi tiết listing: media, highlight, SKU, specifications (MongoDB) |
| `/admin/inventory` | Danh sách tồn kho, tạo inventory, điều chỉnh on-hand, xem movement và kho xuất hàng của SKU |
| `/admin/reservations` | Danh sách reservation, tạo giữ hàng, release/commit |
| `/admin/reviews` | Đánh giá đã duyệt, lọc theo sản phẩm, xem chi tiết + ảnh |
| `/admin/users` | CRUD người dùng, soft-close |
| `/admin/users/[id]` | Hồ sơ người dùng và CRUD địa chỉ |
| `/admin/sellers` | CRUD nhà bán |
| `/admin/sellers/[id]` | Hồ sơ seller, địa chỉ BUSINESS/WAREHOUSE/RETURN, payout account |

### Kênh người bán (seller)

Kênh riêng tại `/seller`, tách khỏi `/admin`. Dữ liệu listing, SKU, media,
highlight, specification và review được giới hạn theo seller đang chọn.

| Route | Chức năng |
|---|---|
| `/seller` | Dashboard listing/SKU/sản phẩm, việc cần làm, trạng thái cửa hàng |
| `/seller/orders` | Xem đơn của seller đang chọn, xác nhận/từ chối đơn và theo dõi shipment |
| `/seller/listings` | Danh sách listing của seller, tạo/sửa/xoá listing DRAFT/REJECTED |
| `/seller/listings/[id]` | Chi tiết listing: media, highlight, SKU, specifications, gán kho xuất hàng cho từng SKU |
| `/seller/products` | Catalog read-only, chọn sản phẩm `APPROVED` để tạo listing |
| `/seller/reviews` | Đánh giá đã duyệt của sản phẩm thuộc seller, xem chi tiết + ảnh |
| `/seller/settings` | Thông tin cửa hàng, địa chỉ, tài khoản nhận tiền |

## Endpoint đã sử dụng

### User Service

- `POST /auth/login`
- `GET/POST /users`, `GET/PUT/DELETE /users/{id}`
- `PUT /users/{id}/profile`
- `GET/POST /users/{userId}/addresses`, `GET/PUT/DELETE /users/{userId}/addresses/{id}`
- `GET/POST /sellers`, `GET/PUT/DELETE /sellers/{id}`
- `GET /sellers/{sellerId}/members/{userId}/active` (kiểm tra membership của seller)
- `GET/POST /sellers/{sellerId}/addresses`, `GET/PUT/DELETE /sellers/{sellerId}/addresses/{id}`
- `GET /sellers/{sellerId}/addresses/pickup?addressId=` (đọc pickup origin công khai cho checkout, không lộ liên hệ)
- `GET/POST /sellers/{sellerId}/payout-accounts`, `GET/PUT/DELETE /sellers/{sellerId}/payout-accounts/{id}`

### Order Service

- `GET /cart`, `POST /cart/items`, `PUT/DELETE /cart/items/{skuId}`, `DELETE /cart` (giỏ hàng lưu DB theo `customer_id`)
- `POST /orders` (Idempotency-Key, GHN staging quote derived from SKU warehouse/customer address, inventory reservation, tự xoá SKU đã đặt khỏi cart)
- `GET /orders`, `GET /orders/{id}`, `POST /orders/{id}/cancel`
- `GET /orders/operations?sellerId=` (Seller/Admin)
- `PATCH /orders/operations/{id}/status` (Seller confirm/reject)

### Shipping Service

- `POST /shipping/quotes`
- `GET /shipments/operations` (Seller/Admin)
- `GET /shipments/orders/{orderId}/picked-up`
- `POST /shipping/webhooks/ghn`, `POST /shipping/webhooks/ghtk`

### Product Service

- `GET/POST /brands`, `GET/PUT/DELETE /brands/{id}`
- `GET/POST /categories`, `GET/PUT/DELETE /categories/{id}`
- `GET/POST /products`, `GET/PUT/DELETE /products/{id}`, `GET /products/search?q=`
- `PATCH /products/{id}/approval` (admin duyệt/từ chối sản phẩm)
- `GET /admin/moderation/brands|categories|reviews?status=` và `PATCH /admin/moderation/{resource}/{id}` (admin duyệt/từ chối, rejection reason bắt buộc)
- `GET/POST /listings`, `GET/PUT/DELETE /listings/{id}`
- `PATCH /listings/{id}/status` (admin duyệt/từ chối hoặc đổi trạng thái listing)
- `POST /listing-media`, `GET /listings/{listingId}/media`, `GET/PUT/DELETE /listing-media/{id}`
- `POST /listing-highlights`, `GET /listings/{listingId}/highlights`, `GET/PUT/DELETE /listing-highlights/{id}`
- `POST /skus`, `GET /listings/{listingId}/skus`, `GET/PUT/DELETE /skus/{id}`
- `PATCH /skus/{id}/warehouse` (gán kho WAREHOUSE/BUSINESS của seller làm pickup origin cho SKU)
- `GET/POST /skus/{skuId}/specifications`, `PUT/DELETE /skus/{skuId}/specifications`
- `POST /inventories`, `GET /inventories`, `GET /inventories/{id}`, `GET /inventories/{id}/movements`, `POST /inventories/{id}/adjustments`
- `GET/POST /inventory-reservations`, `GET /inventory-reservations/{id}`, `POST /inventory-reservations/{id}/release`, `POST /inventory-reservations/{id}/commit`
- `GET/POST /reviews`, `GET/PUT/DELETE /reviews/{id}`
- `GET /reviews/{reviewId}/images`

## Giới hạn hiện tại

Các giới hạn dưới đây đến từ backend, không phải từ frontend:

- **Payment**: chưa có payment provider/transaction lifecycle; Order hiện chỉ ghi nhận checkout và phí vận chuyển.
- **Admin Service / Chat Service**: chưa nằm trong luồng order/checkout hiện tại; Admin là giao diện quản trị, còn quyền moderation được kiểm tra trực tiếp ở Product Service.
- **Duyệt sản phẩm/listing**: admin có thể duyệt trực tiếp trong giao diện qua
  `PATCH /products/{id}/approval` và `PATCH /listings/{id}/status`. Listing chỉ
  tạo được cho sản phẩm `APPROVED`.
- **Duyệt thương hiệu/danh mục/đánh giá**: dùng `/admin/moderation` và yêu cầu `ROLE_ADMIN`; từ chối bắt buộc có lý do.
- **Order split theo seller + kho**: checkout tạo một Order riêng cho mỗi cặp seller/kho xuất hàng để mỗi đơn chỉ có một pickup origin và một carrier quote. Nhiều seller hoặc nhiều kho có thể sinh nhiều order; đây chưa phải parent-order/checkout transaction atomic.
- **SKU warehouse**: mỗi SKU gắn tối đa một `warehouseAddressId` (WAREHOUSE/BUSINESS của seller) vì Product Service đang có một inventory aggregate cho mỗi SKU. Nếu seller cần tách tồn kho theo nhiều kho, cần đổi schema inventory thành nhiều bản ghi/SKU.
- **Cart**: giỏ hàng yêu cầu đăng nhập `ROLE_CUSTOMER`; chưa hỗ trợ giỏ khách vãng lai hoặc merge giỏ localStorage cũ. Checkout vẫn giới hạn VND và GHN staging.
- **Inventory**: không có PUT/DELETE; mọi thay đổi phải qua adjustment với
  `idempotencyKey`.
- **Reservation**: Order Service tạo reservation khi checkout; seller confirm sẽ commit reservation, client cancel hoặc seller reject sẽ release/restock theo trạng thái thực tế.
- **Payout account**: `accountReference` chỉ trả về 4 ký tự cuối; khi cập nhật
  phải nhập lại toàn bộ tham chiếu và verification reset về `PENDING`.
- **Payout encryption key**: User Service cần biến
  `USER_PAYOUT_ENCRYPTION_KEY_BASE64` (Base64 của đúng 32 byte). Nếu thiếu,
  endpoint tạo/cập nhật payout trả HTTP 500; xem `backend/user-service/.env.example`.
- **Seller membership**: User Service chưa có endpoint “list seller của tôi”.
  Frontend tải `/sellers?size=200` rồi kiểm tra
  `/sellers/{sellerId}/members/{userId}/active` cho từng seller. Cách này đúng
  nhưng không mở rộng tốt khi có rất nhiều seller.
- **Seller inventory**: Product Service đang giới hạn `/inventories/**` và
  `/inventory-reservations/**` cho `ROLE_ADMIN`, nên kênh người bán chưa có màn
  hình tồn kho dù JWT seller có authority `inventory:*`.
- **Seller catalog**: seller không có `product:manage`, nên `/seller/products`
  chỉ đọc catalog và tạo listing từ sản phẩm `APPROVED`.
- **Seller review**: `GET /reviews` chỉ lọc theo `productId`, không có
  `sellerId`/`listingId`; trang seller tải tối đa 200 đánh giá gần nhất rồi lọc
  theo sản phẩm của cửa hàng.
- **User create**: API tạo user không đặt mật khẩu đăng nhập.

## Cấu trúc thư mục

```text
src/
├── app/
│   ├── (shop)/            # Cửa hàng: home, products, login, account
│   ├── admin/             # Khu quản trị
│   └── seller/            # Kênh người bán
├── components/
│   ├── admin/             # Admin shell/layout
│   ├── catalog/           # Listing workspace dùng chung admin/seller
│   ├── seller/            # Seller shell/layout
│   ├── shop/              # Header, footer, layout, product card
│   ├── icons.js           # Bộ icon SVG nội bộ
│   └── ui.js              # Button, Card, Modal, Form, Table, Pagination…
└── lib/
    ├── api.js             # API client, proxy mapping, lỗi, health check
    ├── auth-context.js    # JWT login/logout và role helpers
    ├── seller-context.js  # Seller hiện tại, membership, seller switcher
    ├── seller-fields.js   # Field config cho địa chỉ/payout seller
    ├── format.js          # Định dạng tiền, ngày, trạng thái, UUID
    └── hooks.js           # useAsync, useDebouncedValue, useMediaQuery
```
