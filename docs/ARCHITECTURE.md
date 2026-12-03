# Kiến trúc hệ thống — Online Shop Platform

## 1. Mô hình kiến trúc: Modular Monolith

Hệ thống được triển khai theo mô hình **Modular Monolith** trên **Spring Boot 3.5.4 (Java 17)**: toàn bộ nghiệp vụ chạy trong một deployable unit duy nhất nhằm giảm độ phức tạp vận hành cho nhóm nhỏ, đồng thời phân tách rõ ranh giới theo module/package:

- `AuthorizedScreen`: xác thực (Spring Security 6), `CustomUserDetails`, rate limit (`AuthRateLimitFilter`), khóa tài khoản tạm thời (`LoginAttemptService`), vô hiệu phiên tức thời (`SessionInvalidationService`, `UserStatusRefreshFilter`), quên/đặt lại mật khẩu chống email enumeration.
- `UserScreen`: quản lý người dùng, phân quyền (`CUSTOMER`, `STAFF`, `ADMIN`), hồ sơ khách hàng/nhân viên.
- `ProductScreen`: danh mục, sản phẩm, kho hàng, nhà cung cấp, yêu thích.
- `Cart`: giỏ hàng theo người dùng đã xác thực (`CartItemService`), kiểm tra sở hữu khi cập nhật/xóa.
- `OrderScreen`: checkout giao dịch (`OrderServiceImpl`), tính giá tập trung (`PricingService`), state machine đơn hàng, địa chỉ hành chính (`Province`, `Ward`).
- `PaymentScreen`: phương thức thanh toán và giao dịch (`TransactionService` — chỉ lưu `card_last4` và `card_brand`, không lưu CVV hay số thẻ đầy đủ).
- `CustomerService`: tiếp nhận báo cáo/khiếu nại sự cố và phản hồi từ nhân viên.
- `StaffOrder`, `StaffDashBoardScreen`, `SaleStatisticScreen`, `ViewInventoryScreen`: màn hình nghiệp vụ nội bộ cho `STAFF`/`ADMIN`.
- `storage`: abstraction lưu trữ tệp (`StorageService`, `FileValidator`, `LocalStorageService`, `S3StorageService`).
- `common`: ngoại lệ nghiệp vụ (`BusinessException`, `ResourceNotFoundException`) và xử lý lỗi tập trung (`GlobalExceptionHandler` + trang lỗi `403`/`404`/`500` tiếng Việt).

---

## 2. Công nghệ được bổ sung trong Giai đoạn 1

| Công nghệ | Dùng để làm gì | Sàn lớn nào dùng tương tự | Cách tắt / thay thế |
| :--- | :--- | :--- | :--- |
| **Spring Security 6 + `thymeleaf-extras-springsecurity6`** | Form login với BCrypt (cost 12), RBAC theo URL + `@PreAuthorize`, chống CSRF toàn ứng dụng, nạp `@AuthenticationPrincipal`, quản lý `SessionRegistry` và làm mới trạng thái/quyền qua `UserStatusRefreshFilter`. | Chuẩn công nghiệp (Shopee, Tiki, Lazada, Amazon đều tách Authentication/RBAC gateway tương đương Spring Security / OAuth2). | Cấu hình tập trung trong `SecurityConfig`; có thể thay thế/mở rộng sang JWT stateless hoặc OAuth2 Resource Server khi cần. |
| **Flyway (`flyway-core`, `flyway-mysql`)** | Quản lý schema CSDL có phiên bản (`V1__baseline.sql` đến `V6__add_login_lockout_fields.sql`), kết hợp Hibernate `ddl-auto: validate` để đảm bảo entity luôn khớp tuyệt đối với bảng thực tế, không mất dữ liệu. | Chuẩn công nghiệp tại mọi sàn TMĐT (Flyway hoặc Liquibase trên MySQL/PostgreSQL). | Tắt bằng `spring.flyway.enabled=false` trong cấu hình nếu quản lý schema qua công cụ ngoài (ví dụ Liquibase/DBA script). |
| **Bucket4j (`bucket4j_jdk17-core`)** | Rate limit theo IP (thuật toán Token Bucket in-memory) cho `POST /authority/signin` và `POST /authority/forgot-password`, trả HTTP `429` khi vượt ngưỡng nhằm chống brute-force và spam email. | Cloudflare Rate Limiting, AWS WAF, Redis Token Bucket tại Shopee/Lazada. | Cấu hình ngưỡng qua `app.security.rate-limit.*`; ở Giai đoạn 2 có thể chuyển backend của Bucket4j sang Redis (`bucket4j-redis`) cho môi trường nhiều instance mà không đổi API filter. |
| **AWS SDK v2 S3 (`software.amazon.awssdk:s3`) + `StorageService`** | Tách logic upload file khỏi controller/service thông qua interface `StorageService`; kiểm tra đuôi file, MIME type, magic bytes (JPEG/PNG/GIF/WebP), kích thước tối đa và tên UUID an toàn trong `FileValidator`. Hỗ trợ local disk và S3/MinIO/R2. | Amazon S3, Cloudflare R2, MinIO tại hầu hết các sàn TMĐT. | Đổi `app.storage.provider=local` (mặc định, dùng `LocalStorageService` lưu vào `app.storage.local-dir`) hoặc `s3` (`S3StorageService` với `app.storage.s3.*`). Chỉ cần triển khai lại `StorageService` nếu đổi nhà cung cấp lưu trữ. |
| **MapStruct** *(chuẩn hóa, bỏ ModelMapper)* | Sinh code mapping DTO ↔ Entity tại compile-time, loại bỏ rủi ro reflection runtime và trùng lặp thư viện mapper. | Các dịch vụ Java hiệu năng cao tại Lazada/Tiki dùng MapStruct thay cho reflection mapper. | Chỉnh sửa hoặc viết mapper thủ công cho từng interface mapper mà không ảnh hưởng tầng service. |
| **Testcontainers MySQL (`spring-boot-testcontainers`, `testcontainers:mysql`)** | Chạy integration test toàn luồng (Flyway + Hibernate `validate` + `InnoDB` locking + MockMvc) trên MySQL 8 thật trong Docker thay cho DB in-memory H2. | Chuẩn CI/CD hiện đại của các đội backend Java/Spring. | Có thể trỏ trực tiếp tới một instance MySQL test cố định qua biến môi trường JDBC nếu môi trường CI không có Docker daemon. |

---

## 3. Các thiết kế bảo mật & toàn vẹn dữ liệu chính (Giai đoạn 1)

1. **Chống bán vượt tồn kho & đảm bảo rollback khi checkout:**
   - Thực thể `Product` có `@Version` (optimistic locking).
   - `OrderServiceImpl.checkout()` sắp xếp các dòng hàng theo `product_id` tăng dần (tránh deadlock), thực hiện trừ kho nguyên tử qua `UPDATE Product p SET p.quantity = p.quantity - :qty WHERE p.product_id = :productId AND p.quantity >= :qty`.
   - Khi một sản phẩm không đủ tồn kho hoặc giỏ hàng rỗng, service ném `OutOfStockException` / `EmptyCartException` (không nuốt exception), để Spring `@Transactional` rollback toàn bộ giao dịch.
2. **State machine & chống IDOR trên đơn hàng:**
   - `Order` gắn trực tiếp `customer` (`customer_id`), mọi thao tác xem/thanh toán/hủy đều kiểm tra quyền sở hữu hoặc vai trò `STAFF`/`ADMIN`.
   - `CUSTOMER` chỉ được chuyển đơn của chính mình từ `PENDING -> CANCELLED` (và hệ thống tự hoàn trả tồn kho qua `restoreStock`).
   - `STAFF`/`ADMIN` chuyển trạng thái theo bảng chuyển hợp lệ: `PENDING -> PROCESSING | CANCELLED`, `PROCESSING -> DELIVERED | CANCELLED`; `DELIVERED` và `CANCELLED` là trạng thái cuối.
3. **Tính giá snapshot bằng `BigDecimal`:**
   - Mọi phép tính tiền được thực hiện một lần tại `PricingService` (`TAX_RATE = 0.08`, làm tròn `HALF_UP` 2 chữ số thập phân) và lưu snapshot cố định lên `Order` (`subtotal`, `discount`, `shipping_fee`, `tax`, `grand_total`) và `OrderDetail` (`unit_price`, `line_total`).
   - Các trang giỏ hàng, checkout, thanh toán và chi tiết đơn hàng đọc cùng snapshot/công thức, không tính nhân/chia `1.08` rời rạc.
4. **Bảo vệ dữ liệu thanh toán thẻ:**
   - `V4__remove_cvv_and_card_number.sql` đã xóa hoàn toàn cột `cvv` và `card_number` khỏi bảng `transaction`.
   - Backend chỉ nhận số thẻ tạm thời để trích xuất `card_last4` (4 số cuối) và `card_brand` (ví dụ `VISA`, `MASTERCARD`), tuyệt đối không lưu CVV hay PAN đầy đủ.
5. **Vô hiệu phiên tức thời khi khóa tài khoản hoặc đổi quyền:**
   - `SessionInvalidationService` gọi `SessionRegistry.expireNow()` ngay khi Admin cập nhật `status != ACTIVE` hoặc đổi `role`.
   - `UserStatusRefreshFilter` đối chiếu trạng thái `users` từ CSDL trên mỗi request đã đăng nhập để hủy `HttpSession` ngay lập tức nếu tài khoản bị khóa/xóa, hoặc đồng bộ quyền mới ngay trong request tiếp theo.

---

## 4. Giai đoạn 2 — Nền tảng hạ tầng

### 4.1 Kế hoạch (viết trước khi code)

| # | Hạng mục | Thay đổi chính | Kiểm tra |
| :--- | :--- | :--- | :--- |
| 1 | Profile `dev` / `test` / `prod` | `application.yml` chỉ chứa phần chung + placeholder `${ENV}`; giá trị mặc định tiện cho máy dev nằm ở `application-dev.yml`; `application-prod.yml` bắt buộc biến môi trường (không có default cho secret). Profile mặc định là `dev`. | Khởi động `prod` thiếu biến → fail fast; `./mvnw verify` dùng `test`. |
| 2 | Log JSON + correlation id | `CorrelationIdFilter` (ưu tiên cao nhất) đọc/sinh `X-Request-Id`, đưa vào MDC `correlationId`, trả lại header. `prod`/docker dùng structured logging ECS của Spring Boot; `dev` giữ log text có `[correlationId]`. | Test header `X-Request-Id`; xem log container. |
| 3 | Redis — Spring Session | `spring-session-data-redis` (repository `indexed`), `SessionRegistry` chuyển sang `SpringSessionBackedSessionRegistry` để vẫn hủy được phiên của user bị khóa trên mọi instance. Bỏ endpoint chết `/giohang/**` (lưu entity JPA không serializable vào session). | Test: đăng nhập → session nằm trong Redis và cookie `SESSION` dùng lại được. |
| 4 | Redis — cache | `@EnableCaching` + `RedisCacheManager` (TTL theo cache). Cache DTO serializable: `categories`, `productDetail`, `homePage`. Xóa cache sau commit khi sản phẩm/danh mục thay đổi (JPA entity listener + trừ/hoàn kho khi checkout/hủy đơn). | Test: cập nhật sản phẩm → cache `productDetail` bị xóa, trang hiển thị dữ liệu mới. |
| 5 | Tồn đọng GĐ1 — `UserStatusRefreshFilter` | Bỏ qua file tĩnh (`/css`, `/js`, `/images`, `/uploads`, `favicon`, `/actuator/health`); trạng thái user cache Redis 30 giây (`userStatus`), xóa ngay khi admin khóa/đổi role hoặc khi bị khóa do sai mật khẩu. | Test: không query DB cho file tĩnh; khóa tài khoản vẫn đá phiên ngay. |
| 6 | Tồn đọng GĐ1 — rate limit | `RateLimitBucketStore` với 2 implementation: Redis (`bucket4j_jdk17-lettuce`, mặc định) và in-memory Caffeine (profile `test`). | Test rate limit hiện có vẫn pass (in-memory); test riêng cho store Redis. |
| 7 | Actuator + Micrometer + Prometheus | Expose `health`, `info`, `metrics`, `prometheus`. Chuỗi bảo mật riêng cho `/actuator/**`: chỉ `health` public, còn lại `ROLE_ADMIN` (form login của admin hoặc HTTP Basic cho Prometheus). Metric riêng: `shop.orders.created`, `shop.checkout.duration`, `shop.payment.failures`. | Test: ẩn danh/CUSTOMER/STAFF bị chặn, ADMIN xem được, `/actuator/health` public. |
| 8 | Dữ liệu seed | Seed idempotent chuyển thành Flyway repeatable migration `db/seed/R__seed_sample_data.sql`, chỉ nạp ở profile `dev`/docker; mở rộng lên 30 sản phẩm dùng đủ 30 ảnh có sẵn. | `docker compose up` → trang chủ có 30 sản phẩm có ảnh. |
| 9 | Docker | `Dockerfile` multi-stage (Maven build → JRE 17, layered jar, user non-root, healthcheck). `docker-compose.yml`: app, MySQL 8, Redis 7, MinIO (+ job tạo bucket), Mailpit; Prometheus + Grafana dưới profile `monitoring`. | `docker compose up -d --build`. |
| 10 | CI | GitHub Actions: build + `./mvnw verify` (Testcontainers chạy được trên runner Ubuntu) + `spotless:check`; Dependabot cho Maven, GitHub Actions, Docker. | Workflow YAML hợp lệ. |
| 11 | Tài liệu | README: chạy bằng docker compose, bảng biến môi trường, mở Grafana. | — |

### 4.2 Công nghệ bổ sung trong Giai đoạn 2

| Công nghệ | Dùng để làm gì | Sàn lớn nào dùng tương tự | Cách tắt / thay thế |
| :--- | :--- | :--- | :--- |
| **Docker + Docker Compose** | Đóng gói app (image multi-stage, chạy user non-root) và dựng toàn bộ hạ tầng phụ thuộc (MySQL, Redis, MinIO, Mailpit, Prometheus, Grafana) bằng một lệnh. | Chuẩn chung: Shopee/Tiki/Lazada chạy container trên Kubernetes; Amazon dùng ECS/EKS. | Vẫn chạy được `./mvnw spring-boot:run` với MySQL/Redis cài sẵn (profile `dev`). Khi deploy thật có thể thay compose bằng Kubernetes/Render/Railway, dùng lại `Dockerfile`. |
| **Redis 7 + Spring Session (`spring-session-data-redis`)** | Lưu `HttpSession` ngoài JVM để chạy nhiều instance sau load balancer mà không cần sticky session; repository `indexed` cho phép tìm và hủy mọi phiên của một user khi bị khóa. | Shopee, Tiki lưu session/token trên Redis cluster; Amazon dùng ElastiCache. | Bỏ dependency `spring-session-data-redis` → quay về session trong Tomcat, `SessionRegistryImpl` tự được dùng lại. Redis managed (Upstash, ElastiCache, Render Key Value) cấu hình qua `REDIS_HOST/PORT/PASSWORD`; đặt `SESSION_REDIS_CONFIGURE_ACTION=none` nếu nhà cung cấp chặn lệnh `CONFIG`. |
| **Spring Cache + Redis (`RedisCacheManager`)** | Cache đọc nhiều/ghi ít: danh sách danh mục, chi tiết sản phẩm, các khối trang chủ, trạng thái user. TTL riêng từng cache, xóa cache sau commit khi dữ liệu đổi. | Shopee/Tiki cache trang chủ, danh mục, chi tiết sản phẩm trên Redis trước DB. | `CACHE_TYPE=none` (tắt hẳn, luôn đọc DB) hoặc `CACHE_TYPE=simple` (cache trong RAM từng instance). Có thể đổi sang Caffeine hai tầng nếu cần. |
| **Bucket4j Redis (`bucket4j_jdk17-lettuce`)** | Bucket rate limit cho đăng nhập/quên mật khẩu lưu trên Redis (thao tác CAS nguyên tử) nên giới hạn đúng khi chạy nhiều instance. | Shopee/Lazada rate limit token bucket trên Redis; Cloudflare/AWS WAF ở edge. | `RATE_LIMIT_STORE=memory` dùng bucket Caffeine trong RAM (mặc định của profile `test`). Thay bằng rate limit ở API gateway/WAF nếu có. |
| **Spring Boot Actuator + Micrometer + Prometheus registry** | `/actuator/health` (liveness/readiness, DB, Redis) cho Docker/K8s; `/actuator/prometheus` xuất metric JVM, HTTP, Hikari và metric nghiệp vụ `shop.orders.created`, `shop.checkout.duration`, `shop.payment.failures`. | Observability stack phổ biến (Prometheus/Grafana tại Shopee, Tiki; Amazon CloudWatch). | `MANAGEMENT_ENDPOINTS=health` để chỉ mở health; bỏ `micrometer-registry-prometheus` nếu dùng hệ khác (Datadog, CloudWatch, OTLP) — Micrometer chỉ cần đổi registry, không đổi code metric. |
| **Prometheus + Grafana** (compose profile `monitoring`) | Thu thập metric định kỳ và dashboard dựng sẵn (đơn tạo, thời gian checkout, lỗi thanh toán, HTTP, JVM). | Tiêu chuẩn ngành; Shopee/Tiki tự vận hành Prometheus/Grafana. | Không bật profile `monitoring` thì không chạy. Thay bằng Grafana Cloud / Datadog bằng cách trỏ scrape tới `/actuator/prometheus`. |
| **Structured logging (Spring Boot ECS JSON) + MDC correlation id** | Mỗi request có `correlationId` (nhận từ header `X-Request-Id` hoặc tự sinh) xuất hiện trong mọi dòng log và trong response header; log dạng JSON để đẩy vào ELK/Loki. | Tiêu chuẩn ngành (Amazon `X-Amzn-Trace-Id`, Shopee/Tiki log tập trung ELK). | `LOG_FORMAT=` (rỗng) để quay về log text; `logstash` thay cho `ecs` nếu stack dùng Logstash. Có thể thay bằng Micrometer Tracing/OpenTelemetry sau này. |
| **MinIO** (compose) | Object storage tương thích S3 cho ảnh upload khi chạy docker (dùng lại `S3StorageService` của GĐ1). | Amazon S3; Shopee/Tiki dùng object storage nội bộ tương thích S3. | `STORAGE_PROVIDER=local` để lưu đĩa; trỏ `S3_ENDPOINT` sang AWS S3 / Cloudflare R2 khi deploy. |
| **Mailpit** (compose) | SMTP giả để xem email (đặt lại mật khẩu) trên giao diện web `http://localhost:8025`, không gửi mail thật khi dev. | Thay thế MailHog; các đội dev dùng sandbox SMTP tương tự. | Đặt `MAIL_HOST/PORT/USERNAME/PASSWORD` trỏ SMTP thật (SES, SendGrid, Gmail). |
| **GitHub Actions + Spotless + Dependabot** | CI mỗi push/PR: build, `./mvnw verify` (Testcontainers), `spotless:check`; Dependabot mở PR cập nhật Maven, Actions, Docker image hằng tuần. | Tiêu chuẩn ngành. | Xóa `.github/workflows/ci.yml` / `.github/dependabot.yml`; có thể thay bằng GitLab CI/Jenkins dùng cùng lệnh Maven. |
