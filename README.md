# Online Shop Platform 🛍️

Hệ thống nền tảng mua sắm trực tuyến (**Online Shopping Platform**) xây dựng bằng **Spring Boot 3.5.4**, **Java 17**, **Thymeleaf**, **Spring Security 6**, **Flyway**, **MySQL 8** và **Redis**.

Tài liệu kiến trúc chi tiết (kèm lý do chọn từng công nghệ và cách tắt/thay thế) xem tại [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). Báo cáo từng giai đoạn: [Giai đoạn 2](docs/PHASE2_REPORT.md), [Giai đoạn 3](docs/PHASE3_REPORT.md).

---

## 🛠️ Công nghệ & Tính năng chính

- **Backend**: Java 17, Spring Boot 3.5.4
  - Spring MVC + Thymeleaf + `thymeleaf-extras-springsecurity6`
  - Spring Security 6 (Form Login, BCrypt cost 12, RBAC theo URL + `@PreAuthorize`, CSRF, xác thực email khi đăng ký)
  - Spring Data JPA (Hibernate `ddl-auto: validate`) + Flyway (`db/migration`, `V1`–`V16`) và dữ liệu mẫu (`db/seed`)
  - **Redis**: Spring Session (lưu phiên & giỏ hàng khách chưa đăng nhập), Spring Cache (danh mục cây, chi tiết sản phẩm, trang chủ, trạng thái tài khoản, dashboard admin), Bucket4j rate limit
  - **Nghiệp vụ thương mại điện tử**: State machine đơn hàng + `PaymentStatus`, sổ địa chỉ khách hàng, tính phí vận chuyển theo vùng/khối lượng, hệ thống Voucher nguyên tử (`PERCENT`, `FIXED`, `FREE_SHIPPING`), Idempotency checkout, VNPay Sandbox (HMAC-SHA512 + IPN idempotent) + ShedLock tự hủy đơn quá hạn, Outbox + gửi email HTML bất đồng bộ, tìm kiếm tiếng Việt không dấu (`FULLTEXT`) + URL SEO `/p/{slug}-{id}` + `sitemap.xml` + gallery thumbnail (Thumbnailator), đánh giá sau mua hàng + sản phẩm tương tự ±30% giá + đã xem gần đây, Dashboard Admin (Chart.js) + Audit Log + quản lý Voucher/Banner/Review + xuất Excel `.xlsx`
  - **Observability**: Spring Boot Actuator, Micrometer + Prometheus, log JSON (ECS) có `correlationId`
  - MapStruct, AWS SDK v2 S3 (`StorageService`: local / S3 / MinIO / R2), Spring Mail, Apache POI, ShedLock, Thumbnailator
- **Hạ tầng local**: Docker Compose — MySQL 8, Redis 7, MinIO, Mailpit, (tùy chọn) Prometheus + Grafana
- **Testing**: JUnit 5, Mockito, Spring Security Test, MockMvc, Testcontainers (`mysql:8.0`, `redis:7-alpine`)
- **CI**: GitHub Actions (Spotless + `./mvnw verify` + build Docker image), Dependabot

---

## 📋 Yêu cầu hệ thống

- **Docker Desktop** (hoặc Docker Engine + Compose v2): bắt buộc để chạy bằng compose và để chạy integration test (Testcontainers).
- **Java JDK 17+**: chỉ cần khi chạy bằng Maven hoặc chạy test trên máy.

---

## 🐳 Chạy nhanh bằng Docker Compose (khuyến nghị)

```bash
git clone https://github.com/hviequang0411-dev/online-shop-platform.git
cd online-shop-platform
cp .env.example .env        # tùy chọn: đổi mật khẩu / cổng; không có .env thì dùng giá trị local mặc định
docker compose up -d --build
```

Lần đầu mất vài phút để build image. Khi container `app` ở trạng thái `healthy` (`docker compose ps`), mở:

| Dịch vụ | Địa chỉ | Ghi chú |
| :--- | :--- | :--- |
| **Cửa hàng** | http://localhost:8080 | 30 sản phẩm mẫu kèm ảnh, cây danh mục 2 cấp, banner, đánh giá, voucher `AURA10`/`AURA50K`/`FREESHIP` |
| **Mailpit** (hộp thư giả) | http://localhost:8025 | Xem email xác thực tài khoản, đặt lại mật khẩu và thông báo đơn hàng |
| **MinIO Console** | http://localhost:9001 | Đăng nhập bằng `MINIO_ROOT_USER` / `MINIO_ROOT_PASSWORD` |
| **Health check** | http://localhost:8080/actuator/health | Công khai |

Tài khoản mẫu (mật khẩu chung `Admin@123`): **`admin`** (ADMIN), **`staff`** (STAFF), **`customer`** (CUSTOMER).

Compose chạy app với profile `prod` (log JSON, cookie, cache template…) và nạp thêm dữ liệu mẫu qua `FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/seed`. Ảnh upload mới được lưu vào MinIO (bucket public-read `onlineshop-uploads`); ảnh của sản phẩm mẫu đóng gói sẵn trong ứng dụng.

```bash
docker compose logs -f app      # xem log JSON (mỗi dòng có correlationId)
docker compose down             # dừng, giữ dữ liệu
docker compose down -v          # dừng và xóa toàn bộ dữ liệu (MySQL, Redis, MinIO, Grafana)
```

**Cổng bị chiếm?** Đổi trong `.env` hoặc ngay trên lệnh, ví dụ: `APP_PORT=8081 MYSQL_PORT=3307 APP_BASE_URL=http://localhost:8081 docker compose up -d`.

### Giám sát: Prometheus + Grafana

Prometheus và Grafana nằm sau compose profile `monitoring` để chạy thường cho nhẹ:

```bash
docker compose --profile monitoring up -d
```

- **Grafana**: http://localhost:3000 — đăng nhập `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` (mặc định local `admin` / `grafana-local-secret`), mở **Dashboards → Online Shop → Online Shop — Tổng quan**. Datasource Prometheus và dashboard được provisioning tự động.
- **Prometheus**: http://localhost:9090 — scrape `http://app:8080/actuator/prometheus` mỗi 15 giây bằng HTTP Basic (`ACTUATOR_USERNAME` / `ACTUATOR_PASSWORD`).

Dashboard gồm: đơn đặt thành công (`shop_orders_placed_total`), thời gian checkout p50/p95/p99 (`shop_checkout_duration_seconds`), số lần thanh toán lỗi (`shop_payment_failures_total`), checkout theo kết quả, HTTP req/s và p95, JVM heap, kết nối HikariCP, tỉ lệ cache hit.

---

## 💻 Chạy bằng Maven (phát triển)

Profile mặc định là `dev`: kết nối MySQL/Redis/Mailpit trên `localhost`, nạp dữ liệu mẫu, tắt cache template.

```bash
docker compose up -d mysql redis mailpit                     # chỉ dựng hạ tầng
export DB_USERNAME=smartshop DB_PASSWORD=smartshop-local     # khớp với compose (hoặc MySQL của bạn)
./mvnw spring-boot:run                                       # Windows: .\mvnw.cmd spring-boot:run
```

Muốn chạy không cần Redis: `CACHE_TYPE=simple RATE_LIMIT_STORE=memory` và bỏ dependency `spring-session-data-redis` (xem [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#42-công-nghệ-bổ-sung-trong-giai-đoạn-2)).

### Profile cấu hình

| Profile | Dùng khi | Đặc điểm |
| :--- | :--- | :--- |
| `dev` (mặc định) | Chạy trên máy dev | Giá trị mặc định trỏ `localhost`, mail qua Mailpit `:1025`, nạp `db/seed`, log text có `[correlationId]` |
| `test` | `./mvnw verify` | MySQL + Redis từ Testcontainers, rate limit in-memory, không nạp seed |
| `prod` | Production và docker compose | Bắt buộc `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `MAIL_HOST`, `APP_BASE_URL` (thiếu là dừng khi khởi động), log JSON ECS, cookie `Secure`, graceful shutdown |

---

## ⚙️ Biến môi trường

Mọi secret chỉ đến từ biến môi trường; `application*.yml` không chứa mật khẩu. Mẫu đầy đủ: [.env.example](.env.example).

**Ứng dụng**

| Biến | Mặc định | Mô tả |
| :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | `dev` | `dev`, `prod` (docker image mặc định `prod`) |
| `DB_URL` | dev: `jdbc:mysql://localhost:3306/smartshop?...` · prod: **bắt buộc** | JDBC URL MySQL 8 |
| `DB_USERNAME` / `DB_PASSWORD` | dev: `root` / *(rỗng)* · prod: **bắt buộc** | Tài khoản MySQL |
| `FLYWAY_LOCATIONS` | dev: `classpath:db/migration,classpath:db/seed` · prod: `classpath:db/migration` | Thêm `classpath:db/seed` để nạp dữ liệu mẫu |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` / `REDIS_DATABASE` | `localhost` / `6379` / *(rỗng)* / `0` | Redis cho session, cache, rate limit |
| `SESSION_TIMEOUT` | `30m` | Thời gian sống của session |
| `SESSION_REDIS_CONFIGURE_ACTION` | `notify-keyspace-events` | Đặt `none` nếu Redis managed chặn lệnh `CONFIG` |
| `SESSION_COOKIE_SECURE` | prod: `true` | Đặt `false` chỉ khi chạy HTTP thuần (compose local) |
| `CACHE_TYPE` | `redis` | `redis`, `simple` (RAM từng instance), `none` (tắt cache) |
| `CACHE_TTL_CATEGORIES` / `CACHE_TTL_PRODUCT_DETAIL` / `CACHE_TTL_HOME_PAGE` / `CACHE_TTL_USER_STATUS` / `CACHE_TTL_ADMIN_DASHBOARD` | `1h` / `10m` / `5m` / `30s` / `60s` | TTL từng cache |
| `RATE_LIMIT_STORE` | `redis` | `redis` (đúng khi nhiều instance) hoặc `memory` |
| `RATE_LIMIT_SIGNIN_PER_MINUTE` / `RATE_LIMIT_FORGOT_PASSWORD_PER_MINUTE` / `RATE_LIMIT_RESEND_VERIFICATION_PER_MINUTE` | `10` / `5` / `5` | Ngưỡng rate limit theo IP |
| `LOGIN_MAX_ATTEMPTS` / `LOGIN_LOCK_DURATION_MINUTES` | `5` / `15` | Khóa tạm tài khoản khi sai mật khẩu |
| `MAIL_HOST` / `MAIL_PORT` | dev: `localhost` / `1025` · prod: **bắt buộc** / `587` | SMTP |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | *(rỗng)* | Tài khoản SMTP |
| `MAIL_SMTP_AUTH` / `MAIL_SMTP_STARTTLS` | dev: `false` · prod: `true` | |
| `MAIL_FROM` | `no-reply@smartshop.local` | Địa chỉ người gửi |
| `APP_BASE_URL` | dev: `http://localhost:8080` · prod: **bắt buộc** | URL công khai, dùng trong link email & sitemap |
| `STORAGE_PROVIDER` | `local` | `local` hoặc `s3` (S3 / MinIO / R2) |
| `STORAGE_LOCAL_DIR` | `data/uploads` | Thư mục ảnh khi `local` |
| `STORAGE_PUBLIC_BASE_URL` | `/uploads` | URL công khai của ảnh (với S3/MinIO là URL tuyệt đối của bucket) |
| `S3_ENDPOINT`, `S3_REGION`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_PATH_STYLE_ACCESS` | *(rỗng)*, `ap-southeast-1`, …, `true` | Cấu hình khi `STORAGE_PROVIDER=s3` |
| `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_PAY_URL`, `VNPAY_RETURN_URL` | *(rỗng = ẩn VNPay)* | Cấu hình cổng thanh toán VNPay sandbox |
| `SHIPPING_WAREHOUSE_PROVINCE` | `01` | Mã tỉnh kho mặc định tính phí ship theo vùng |
| `ORDER_UNPAID_EXPIRE_MINUTES` / `ORDER_AUTO_CANCEL_CRON` | `30` / `0 * * * * *` | Thời hạn tự hủy đơn online chưa thanh toán (ShedLock) |
| `OUTBOX_POLL_MS` / `SCHEDULING_ENABLED` | `5000` / `true` | Chu kỳ quét `outbox_event` và bật/tắt `@Scheduled` |
| `MANAGEMENT_ENDPOINTS` | `health,info,metrics,prometheus` | Actuator endpoint được mở |
| `ACTUATOR_USERNAME` / `ACTUATOR_PASSWORD` | *(rỗng = tắt)* | Tài khoản HTTP Basic cho Prometheus (chỉ có quyền ADMIN trên `/actuator/**`) |
| `LOG_FORMAT` | prod: `ecs` | `ecs`, `logstash`, `gelf`; rỗng = log text |
| `SERVER_PORT` | `8080` | Cổng HTTP |
| `FORWARD_HEADERS_STRATEGY` | `none` | `native` khi chạy sau reverse proxy tin cậy (lấy đúng IP client) |

**Chỉ dùng cho docker compose**

| Biến | Mặc định local | Mô tả |
| :--- | :--- | :--- |
| `APP_PORT`, `MYSQL_PORT`, `REDIS_PORT_HOST`, `MINIO_API_PORT`, `MINIO_CONSOLE_PORT`, `MAILPIT_SMTP_PORT`, `MAILPIT_UI_PORT`, `PROMETHEUS_PORT`, `GRAFANA_PORT` | `8080`, `3306`, `6379`, `9000`, `9001`, `1025`, `8025`, `9090`, `3000` | Cổng publish ra máy host |
| `DB_NAME` | `smartshop` | Tên database |
| `MYSQL_ROOT_PASSWORD` | `root-local-secret` | Mật khẩu root MySQL container |
| `MINIO_ROOT_USER` / `MINIO_ROOT_PASSWORD` | `minioadmin` / `minio-local-secret` | Tài khoản MinIO (app dùng làm S3 key) |
| `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` | `admin` / `grafana-local-secret` | Đăng nhập Grafana |

> Giá trị mặc định trong `docker-compose.yml` chỉ dành cho stack local. Khi deploy thật, đặt toàn bộ secret trong môi trường của nền tảng (Render, Railway, Kubernetes Secret…).

---

## 🔭 Quan sát hệ thống (Observability)

| Endpoint | Quyền |
| :--- | :--- |
| `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` | Công khai (chi tiết DB/Redis chỉ hiện với ADMIN) |
| `/actuator/info`, `/actuator/metrics`, `/actuator/prometheus` | Chỉ `ADMIN`: phiên đăng nhập web của admin, hoặc HTTP Basic bằng **tài khoản scrape** `ACTUATOR_USERNAME/PASSWORD`. Tài khoản web (kể cả admin) **không** dùng được HTTP Basic, vì đường này không có rate limit/khóa tài khoản. |

- Mỗi response có header `X-Request-Id`; gửi kèm header này (hoặc `X-Correlation-Id`) để nối log giữa các hệ thống. Giá trị nằm trong trường `correlationId` của từng dòng log.
- Metric nghiệp vụ: `shop_orders_placed_total{payment_type}`, `shop_checkout_duration_seconds{outcome}`, `shop_payment_failures_total{reason}`.

---

## 🧪 Kiểm thử

Đảm bảo **Docker** đang chạy (Testcontainers tự khởi tạo `mysql:8.0` và `redis:7-alpine`), sau đó:

```bash
./mvnw verify               # Windows: .\mvnw.cmd verify
./mvnw spotless:check       # kiểm tra format như CI; sửa tự động: ./mvnw spotless:apply
```

---

## 🔗 Các đường dẫn chính (Endpoints)

| Chức năng | Đường dẫn | Quyền truy cập |
| :--- | :--- | :--- |
| **Trang chủ / Danh sách / Chi tiết SEO** | `http://localhost:8080/guest`, `/product/list`, `/p/{slug}-{id}` | Công khai |
| **Đăng nhập / Đăng ký / Xác thực email** | `http://localhost:8080/authority/signin`, `/authority/signup`, `/authority/verify-email` | Công khai |
| **Quên mật khẩu** | `http://localhost:8080/authority/forgot-password` | Công khai (có rate limit) |
| **Giỏ hàng & Checkout** | `http://localhost:8080/cart/cart-list`, `/checkout` | Công khai giỏ khách / Đã đăng nhập checkout |
| **Đơn hàng & Sổ địa chỉ & Đánh giá** | `http://localhost:8080/order/order-list`, `/profile/addresses`, `/reviews` | Đã đăng nhập |
| **Quản lý đơn hàng / Kho / NCC / Duyệt đánh giá** | `http://localhost:8080/staff/orders`, `/inventory`, `/suppliers`, `/product`, `/admin/reviews` | `STAFF`, `ADMIN` |
| **Admin Dashboard / Voucher / Banner / Audit Log / Tài khoản** | `http://localhost:8080/admin/dashboard`, `/admin/vouchers`, `/admin/banners`, `/admin/audit-logs`, `/account-list` | `ADMIN` |
| **Actuator** | `http://localhost:8080/actuator/health` (công khai), `/actuator/prometheus` | `ADMIN` |

---

## 👨‍💻 Tác giả

- GitHub: [@hviequang0411-dev](https://github.com/hviequang0411-dev)
- Repository: [online-shop-platform](https://github.com/hviequang0411-dev/online-shop-platform.git)
