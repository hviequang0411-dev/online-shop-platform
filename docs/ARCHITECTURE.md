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
| **Flyway (`flyway-core`, `flyway-mysql`)** | Quản lý schema CSDL có phiên bản (`V1__baseline.sql` đến `V16__admin_banner_and_audit_log.sql`), kết hợp Hibernate `ddl-auto: validate` để đảm bảo entity luôn khớp tuyệt đối với bảng thực tế, không mất dữ liệu. | Chuẩn công nghiệp tại mọi sàn TMĐT (Flyway hoặc Liquibase trên MySQL/PostgreSQL). | Tắt bằng `spring.flyway.enabled=false` trong cấu hình nếu quản lý schema qua công cụ ngoài (ví dụ Liquibase/DBA script). |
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
   - `UserStatusRefreshFilter` đối chiếu trạng thái tài khoản trên mỗi request đã đăng nhập để hủy `HttpSession` ngay lập tức nếu tài khoản bị khóa/xóa, hoặc đồng bộ quyền mới ngay trong request tiếp theo. (Giai đoạn 2: bỏ qua file tĩnh và đọc trạng thái từ cache Redis ngắn hạn — xem mục 4.3.)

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
| 7 | Actuator + Micrometer + Prometheus | Expose `health`, `info`, `metrics`, `prometheus`. Chuỗi bảo mật riêng cho `/actuator/**`: chỉ `health` public, còn lại `ROLE_ADMIN` (form login của admin, hoặc HTTP Basic chỉ bằng tài khoản scrape của Prometheus). Metric riêng: `shop.orders.placed`, `shop.checkout.duration`, `shop.payment.failures`. | Test: ẩn danh/CUSTOMER/STAFF bị chặn, ADMIN xem được, `/actuator/health` public. |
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
| **Spring Boot Actuator + Micrometer + Prometheus registry** | `/actuator/health` (liveness/readiness, DB, Redis) cho Docker/K8s; `/actuator/prometheus` xuất metric JVM, HTTP, Hikari và metric nghiệp vụ `shop.orders.placed`, `shop.checkout.duration`, `shop.payment.failures`. | Observability stack phổ biến (Prometheus/Grafana tại Shopee, Tiki; Amazon CloudWatch). | `MANAGEMENT_ENDPOINTS=health` để chỉ mở health; bỏ `micrometer-registry-prometheus` nếu dùng hệ khác (Datadog, CloudWatch, OTLP) — Micrometer chỉ cần đổi registry, không đổi code metric. |
| **Prometheus + Grafana** (compose profile `monitoring`) | Thu thập metric định kỳ và dashboard dựng sẵn (đơn tạo, thời gian checkout, lỗi thanh toán, HTTP, JVM). | Tiêu chuẩn ngành; Shopee/Tiki tự vận hành Prometheus/Grafana. | Không bật profile `monitoring` thì không chạy. Thay bằng Grafana Cloud / Datadog bằng cách trỏ scrape tới `/actuator/prometheus`. |
| **Structured logging (Spring Boot ECS JSON) + MDC correlation id** | Mỗi request có `correlationId` (nhận từ header `X-Request-Id` hoặc tự sinh) xuất hiện trong mọi dòng log và trong response header; log dạng JSON để đẩy vào ELK/Loki. | Tiêu chuẩn ngành (Amazon `X-Amzn-Trace-Id`, Shopee/Tiki log tập trung ELK). | `LOG_FORMAT=` (rỗng) để quay về log text; `logstash` thay cho `ecs` nếu stack dùng Logstash. Có thể thay bằng Micrometer Tracing/OpenTelemetry sau này. |
| **MinIO** (compose, image `pgsty/minio`) | Object storage tương thích S3 cho ảnh upload khi chạy docker (dùng lại `S3StorageService` của GĐ1). MinIO đã ngừng phát hành image `minio/minio` chính thức, nên compose dùng bản build cộng đồng `pgsty/minio` / `pgsty/mc` (cùng mã nguồn MinIO, AGPLv3). | Amazon S3; Shopee/Tiki dùng object storage nội bộ tương thích S3. | `STORAGE_PROVIDER=local` để lưu đĩa; trỏ `S3_ENDPOINT` sang AWS S3 / Cloudflare R2 khi deploy; có thể thay service `minio` bằng store S3-compatible khác (SeaweedFS, Garage) mà không đổi code. |
| **Mailpit** (compose) | SMTP giả để xem email (đặt lại mật khẩu) trên giao diện web `http://localhost:8025`, không gửi mail thật khi dev. | Thay thế MailHog; các đội dev dùng sandbox SMTP tương tự. | Đặt `MAIL_HOST/PORT/USERNAME/PASSWORD` trỏ SMTP thật (SES, SendGrid, Gmail). |
| **GitHub Actions + Spotless + Dependabot** | CI mỗi push/PR: build, `./mvnw verify` (Testcontainers), `spotless:check`; Dependabot mở PR cập nhật Maven, Actions, Docker image hằng tuần. | Tiêu chuẩn ngành. | Xóa `.github/workflows/ci.yml` / `.github/dependabot.yml`; có thể thay bằng GitLab CI/Jenkins dùng cùng lệnh Maven. |

### 4.3 Thiết kế chính (Giai đoạn 2)

1. **Package mới:** `common/cache` (`CacheConfig`, `CacheNames`, `CacheEvictor`), `common/metrics` (`ShopMetrics`), `common/logging` (`CorrelationIdFilter`), `AuthorizedScreen/security/ratelimit` (`RateLimitBucketStore` + 2 implementation).
2. **Session trên Redis:** cookie `SESSION` (HttpOnly, SameSite=Lax, `Secure` ở prod). `SessionRegistry` là `SpringSessionBackedSessionRegistry`, nên `SessionInvalidationService` hủy được phiên của user bị khóa dù phiên đó do instance khác phục vụ. Mật khẩu (hash) bị xóa khỏi principal sau khi đăng nhập (`CredentialsContainer`) để không nằm trong Redis. Thymeleaf render trọn trang trước khi ghi response (`produce-partial-output-while-processing: false`), vì session (CSRF token) có thể được tạo giữa chừng trang lớn.
3. **Cache:** chỉ cache DTO serializable (`CategoryDto`, `ProductDetailView`, `ProductResponse`), không cache entity JPA (proxy lazy không serialize an toàn). Xóa cache **sau commit** (`CacheEvictor` + `TransactionSynchronization`) để một request đọc song song không nạp lại dữ liệu cũ vào cache. `CatalogCacheListener` (JPA `@PostPersist/@PostUpdate/@PostRemove`) bắt mọi đường ghi Product/Category; riêng `deductStock`/`restoreStock` là bulk UPDATE nên `OrderServiceImpl` xóa `productDetail` thủ công. Grid trang chủ chỉ cache 5 trang đầu, `size <= 50` để tham số request không làm phình Redis. Redis lỗi → `LoggingCacheErrorHandler` ghi log và đọc thẳng DB.
4. **`UserStatusRefreshFilter`:** bỏ qua file tĩnh; trạng thái tài khoản lấy từ `UserStatusService` (`@Cacheable userStatus`, TTL 30 giây). Snapshot giữ `lockedUntil` và so sánh lúc đọc nên khóa tạm hết hạn không bị coi là còn khóa. Cache bị xóa khi admin đổi trạng thái/role và khi khóa/mở khóa do đăng nhập sai.
5. **Rate limit:** `RedisRateLimitBucketStore` dùng Bucket4j CAS trên Lettuce (kết nối riêng, key `onlineshop:rate-limit:*` tự hết hạn khi bucket đầy lại). Khi Redis không truy cập được thì cho request đi qua (fail-open) và ghi cảnh báo — chống brute-force mật khẩu vẫn còn lớp khóa tài khoản theo số lần sai.
6. **Actuator:** `SecurityFilterChain` riêng (`@Order(1)`, `EndpointRequest.toAnyEndpoint()`): `health` public (chi tiết chỉ cho ADMIN), còn lại `ROLE_ADMIN` qua phiên đăng nhập hoặc HTTP Basic. HTTP Basic **chỉ** nhận tài khoản scrape (`ACTUATOR_USERNAME/PASSWORD`, tồn tại riêng trong chuỗi này, không đăng nhập được vào web); tài khoản web không được nhận qua Basic vì đường này bỏ qua rate limit và bộ đếm đăng nhập sai. Không cấu hình tài khoản scrape thì Basic luôn bị từ chối.
7. **Metric nghiệp vụ:** `shop_orders_placed_total{payment_type}`, `shop_checkout_duration_seconds{outcome}` (histogram: `success`, `out_of_stock`, `empty_cart`, `rejected`, `error`), `shop_payment_failures_total{reason}` (`rejected`, `not_found`, `forbidden`, `error`). Tên dùng `placed` thay vì `created` vì Prometheus client cắt hậu tố `_created`.
8. **Dữ liệu mẫu:** `db/seed/R__seed_sample_data.sql` là Flyway repeatable migration chỉ nằm trong locations của profile `dev` và của compose; mọi câu lệnh là `INSERT IGNORE` nên không ghi đè dữ liệu đã có. `ignore-migration-patterns: repeatable:missing` để DB đã từng seed vẫn validate khi chạy không có location seed. Ảnh mẫu đóng gói trong jar, luôn phục vụ tại `/uploads/**` kể cả khi ảnh upload mới đi S3/MinIO.

---

## 5. Giai đoạn 3 — Nghiệp vụ sàn thương mại điện tử

### 5.1 Công nghệ bổ sung trong Giai đoạn 3

| Công nghệ | Dùng để làm gì | Sàn lớn nào dùng tương tự | Cách tắt / thay thế |
| :--- | :--- | :--- | :--- |
| **VNPay Sandbox (`VnPayGateway`, HMAC-SHA512)** | Thanh toán trực tuyến có ký tham số HMAC-SHA512, kiểm tra chữ ký + số tiền + trạng thái đơn ở **IPN** (nguồn sự thật, idempotent) qua `PaymentGateway` interface. | Tích hợp cổng thanh toán VNPay/MoMo/ZaloPay chuẩn tại Việt Nam (Tiki, Sendo, CellphoneS). | Không cấu hình `VNPAY_TMN_CODE`/`VNPAY_HASH_SECRET` → cổng tự ẩn khỏi màn checkout; thêm cổng mới (`MOMO`) chỉ cần implement `PaymentGateway`. |
| **ShedLock (`shedlock-spring` + `shedlock-provider-jdbc-template`)** | Khóa phân tán trên bảng `shedlock` để job định kỳ (`ExpiredUnpaidOrderCleanupJob` chạy mỗi phút) chỉ thực thi trên một instance duy nhất khi chạy đa node. | Tiêu chuẩn ngành thay cho Quartz clustering nặng nề (hoặc dùng leader election của Kubernetes). | `SCHEDULING_ENABLED=false` để tắt job ở môi trường test/worker phụ; có thể chuyển sang `shedlock-provider-redis-spring` nếu muốn khóa trên Redis. |
| **Transactional Outbox + Spring Mail (`@Async` HTML Thymeleaf)** | Listener `@TransactionalEventListener(phase = BEFORE_COMMIT)` ghi `OrderPlacedEvent`, `OrderStatusChangedEvent`, `PaymentSucceededEvent` vào bảng `outbox_event` cùng transaction nghiệp vụ; `OutboxRelay` poll định kỳ, gửi email HTML render bằng Thymeleaf trên thread pool riêng. | Amazon, Shopee, Lazada dùng Outbox Pattern trước khi đẩy sang Kafka/RabbitMQ để không mất sự kiện khi crash. | Đổi `OutboxRelay` thành producer đẩy `payload` sang Kafka/RabbitMQ mà giữ nguyên toàn bộ nơi phát sự kiện trong service; điều chỉnh chu kỳ poll qua `OUTBOX_POLL_MS`. |
| **MySQL 8 `FULLTEXT` + chuẩn hóa tiếng Việt (`VietnameseTextUtils`)** | Sinh cột `search_text` không dấu (xử lý cả `đ → d`, `Đ → D`) + chỉ mục `FULLTEXT INDEX` cho truy vấn tìm kiếm qua interface `ProductSearchService`, kết hợp gợi ý `/api/search/suggest`. | Các hệ vừa/nhỏ dùng MySQL Fulltext hoặc PostgreSQL `pg_trgm`/`tsvector` trước khi tách search engine. | Xem mục 5.2 bên dưới để thay bằng **Elasticsearch / OpenSearch**. |
| **Thumbnailator (`net.coobird:thumbnailator`)** | Tự động tạo ảnh thu nhỏ `400×400` JPEG khi nhân viên upload ảnh sản phẩm, ảnh gallery (`product_image`), banner hoặc ảnh đánh giá, lưu qua `StorageService`. | Amazon/Shopee tạo nhiều kích cỡ thumbnail qua pipeline xử lý ảnh (libvips, Thumbor, Imgproxy). | Có thể tách sang service xử lý ảnh bất đồng bộ (Lambda/Thumbor) kích hoạt từ S3/R2 hoặc tắt trong `ImageThumbnailService`. |
| **Chart.js (CDN) + Apache POI (`.xlsx`)** | Hiển thị biểu đồ doanh thu ròng theo ngày/tuần/tháng trên `/admin/dashboard` và xuất báo cáo Excel 2 sheet (`DoanhThuTheoNgay`, `ChiTietDonHang`) tại `/admin/reports/orders.xlsx`. | Metabase/Superset nội bộ hoặc Chart.js/ECharts cho dashboard quản trị nhẹ. | Có thể thay Chart.js bằng bất kỳ thư viện chart JS nào đọc mảng JSON từ controller; Giai đoạn 4–5 sẽ gói tài nguyên frontend cục bộ và siết CSP. |

### 5.2 Cách thay thế `MySqlProductSearchService` bằng Elasticsearch / OpenSearch

1. `ProductController`, `HomeServiceImpl` và `SearchSuggestController` chỉ phụ thuộc vào interface `ProductSearchService` (`search(ProductSearchCriteria)` và `suggest(query, limit)`).
2. Khi lưu lượng hoặc độ phức tạp truy vấn tăng (gõ sai chính tả fuzzy, synonym, faceted aggregation tốc độ cao):
   - Tạo `ElasticsearchProductSearchService implements ProductSearchService` gắn `@Primary` hoặc điều kiện `@ConditionalOnProperty(name = "app.search.provider", havingValue = "elasticsearch")`.
   - Bổ sung đồng bộ chỉ mục bất đồng bộ: phát event khi `Product` thay đổi → ghi `outbox_event` → worker đẩy document lên Elasticsearch/OpenSearch (zero dual-write race).
   - Không cần sửa bất kỳ controller hay template Thymeleaf nào.

### 5.3 Thiết kế nghiệp vụ chính (Giai đoạn 3)

1. **Order State Machine & `PaymentStatus`:** `OrderStatus` tách biệt với `PaymentStatus` (`UNPAID`, `PAID`, `REFUND_PENDING`, `REFUNDED`). Mọi chuyển đổi hợp lệ đi qua `OrderServiceImpl.transition()`, ghi lịch sử vào `order_status_history`, và chỉ hoàn kho + hoàn lượt voucher đúng một lần khi `newStatus.restoresStock()`.
2. **Checkout toàn vẹn, vận chuyển, voucher & giỏ khách:** `PricingService` vẫn là nguồn tính tiền duy nhất (`subtotal - discount + shippingFee + tax`, `TAX_RATE = 0.08`). `ZoneShippingFeeCalculator` tính phí theo vùng kho và tổng khối lượng đơn. `VoucherService` dùng `VoucherRepository.claimUsage` (`UPDATE ... WHERE` có điều kiện) + kiểm tra `per_user_limit` chống vượt giới hạn khi đặt đồng thời. `Order.idempotency_key` chặn tạo trùng đơn; `OrderRequest.cartItemIds` cho phép thanh toán một phần giỏ hàng; `GuestCartService` lưu giỏ chưa đăng nhập trong session Redis và gộp vào giỏ DB khi đăng nhập thành công.
3. **Đánh giá xác thực mua hàng & tương tác:** `product_review` ràng buộc `UNIQUE (order_id, product_id)`; `ProductReviewService` bắt buộc người gửi là chủ đơn ở trạng thái `DELIVERED` hoặc `COMPLETED` có chứa đúng sản phẩm đó, tính lại `product.rating` (làm tròn 1 chữ số thập phân) và `product.review_count` ngay khi thêm hoặc ẩn/hiện đánh giá, đồng thời xóa cache `productDetail` và `homePage`. `RecentlyViewedService` lưu danh sách tối đa 20 ID gần nhất trong session; sản phẩm tương tự lọc cùng danh mục trong khoảng ±30% `effectivePrice`.
4. **Quản trị & Audit Log:** `AdminDashboardService` tổng hợp doanh thu chỉ từ đơn `payment_status = 'PAID'` và `status NOT IN ('CANCELLED', 'RETURNED', 'REFUNDED')` (đồng bộ với `SalesStatisticsService`), cache `adminDashboard` TTL 60 giây và chủ động evict khi đặt đơn/thanh toán/chuyển trạng thái. `AuditLogService` ghi thao tác nhạy cảm (`USER_STATUS_UPDATE`, `USER_ROLE_UPDATE`, `ORDER_STATUS_UPDATE`, `PRODUCT_UPDATE`, `STOCK_IMPORT`, `VOUCHER_*`, `REVIEW_HIDE`/`UNHIDE`, `BANNER_*`) kèm metadata JSON và IP client vào `audit_log`.

