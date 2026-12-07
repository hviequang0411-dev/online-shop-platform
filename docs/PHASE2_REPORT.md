# Báo cáo Giai đoạn 2 — Nền tảng hạ tầng

> Ngày 06/12/2026 · Nhánh `phase-2-infrastructure` (17 commit so với `main`, **chưa merge, chưa push**).
> Thiết kế chi tiết: `docs/ARCHITECTURE.md` mục 4. Kế hoạch tiếp theo: `docs/PHASE3-5_PLAN.md`.

## 1. Kết luận

Giai đoạn 2 đạt định nghĩa hoàn thành trong `UPGRADE_PROMPT.md`, trừ một mục chuyển sang Giai đoạn 3 (giỏ hàng khách chưa đăng nhập, mục 4):

- `./mvnw verify` pass: **70** test, 0 lỗi (MySQL 8 + Redis 7 thật qua Testcontainers).
- `docker compose up -d --build` dựng đủ app + MySQL + Redis + MinIO + Mailpit (+ Prometheus/Grafana với profile `monitoring`); app có 30 sản phẩm seed kèm ảnh.
- Review phát hiện 3 lỗi (mục 3), đã sửa trong 2 commit có test.

## 2. Đã làm

| # | Hạng mục | Kết quả | Kiểm chứng |
| :--- | :--- | :--- | :--- |
| 1 | Profile `dev` / `test` / `prod` | `application.yml` chung, secret chỉ đọc từ biến môi trường; `prod` dừng khi thiếu `DB_URL`, `MAIL_HOST`, `APP_BASE_URL`… | Test chạy profile `test`; compose chạy `prod`. |
| 2 | Log JSON + correlation id | `CorrelationIdFilter` nhận/sinh `X-Request-Id`, đưa vào MDC và header phản hồi; log ECS JSON ở `prod`. | `CorrelationIdFilterTest`. |
| 3 | Session trên Redis | Spring Session (repository `indexed`); khóa tài khoản vẫn hủy được phiên trên mọi instance. | `RedisSessionIntegrationTest`. |
| 4 | Cache Redis | Danh mục, chi tiết sản phẩm, khối trang chủ, trạng thái user; xóa cache sau commit; Redis lỗi thì đọc DB. | `CatalogCacheIntegrationTest`, `UserStatusCacheIntegrationTest`. |
| 5 | Rate limit trên Redis | Bucket4j Lettuce (CAS), fail-open khi Redis lỗi; in-memory cho test. | `RedisRateLimitBucketStoreTest`. |
| 6 | Actuator + Prometheus + Grafana | `/actuator/health` public, còn lại chỉ ADMIN; metric `shop_orders_placed_total`, `shop_checkout_duration_seconds`, `shop_payment_failures_total`; dashboard Grafana dựng sẵn. | `ActuatorSecurityIntegrationTest`, `BusinessMetricsIntegrationTest`. |
| 7 | Flyway + seed | Seed là repeatable migration `db/seed/R__seed_sample_data.sql` (`INSERT IGNORE`), chỉ nạp ở `dev`/compose. | `SeedDataIntegrationTest`. |
| 8 | Docker | `Dockerfile` multi-stage, layered jar, user non-root, healthcheck; `docker-compose.yml` 5 service + 2 service monitoring. | Smoke test bên dưới. |
| 9 | CI | GitHub Actions: Spotless, `verify` với Testcontainers, build image, kiểm tra compose; Dependabot (Maven, Actions, Docker). | Chưa chạy trên GitHub vì nhánh chưa push. |
| 10 | Tài liệu | README (chạy compose, biến môi trường, Grafana), ARCHITECTURE mục 4. | — |

**Smoke test compose** (stack đang chạy, app ở cổng `APP_PORT` = 8081 vì máy dev đã có dịch vụ khác chiếm 8080): `/actuator/health` 200, `/guest` 200, `/product/list` 200, `/product/detailproduct/1` 200, `/account-list` chuyển hướng đăng nhập, `/actuator/prometheus` 401 khi không xác thực.

## 3. Lỗi phát hiện khi review và đã sửa

| Lỗi | Ảnh hưởng | Sửa (commit) |
| :--- | :--- | :--- |
| Trang chi tiết hiển thị `salePrice` nhưng giỏ, checkout và snapshot đơn tính theo `price`; trang chủ gạch giá giả `price × 1.15`. Đây là lỗi còn sót của mục 6 Giai đoạn 1 ("tổng tiền khớp ở mọi trang"). | Khách trả nhiều hơn giá đã thấy (ví dụ áo Adidas seed: thấy 585.000 ₫, bị tính 650.000 ₫); giá gốc hiển thị không có thật. | `Product#getEffectivePrice` là giá duy nhất để hiển thị và tính tiền; chỉ gạch giá niêm yết khi thật sự cao hơn. (`bcb76b0`) |
| Tham số `sort`/`orderBy` nhận chuỗi tự do. | Giá trị lạ trả 500; grid trang chủ được cache theo giá trị `sort` nên mỗi chuỗi khác nhau tạo một key Redis mới; `size` không giới hạn. | `PageParams`: whitelist field sắp xếp, giới hạn `size ≤ 50`, trạng thái lọc lạ bị bỏ qua. (`05ed8ce`) |
| Giỏ hàng nhận số lượng ≤ 0 hoặc vượt tồn kho khi cập nhật. | Giỏ chứa dòng âm/0; lỗi chỉ lộ ra lúc checkout. | Kiểm tra số lượng > 0 và ≤ tồn kho khi thêm/cập nhật. (`05ed8ce`) |

Test mới: `Phase2ReviewFixesIntegrationTest` (3 test).

## 4. Chưa làm / còn tồn đọng

| Mục | Ghi chú | Chuyển sang |
| :--- | :--- | :--- |
| ~~Giỏ hàng khách chưa đăng nhập trên Redis~~ | Đã làm ở bước hoàn thiện (mục 7). | — |
| Trang thanh toán vẫn gửi số thẻ đầy đủ lên server | Server chỉ lưu 4 số cuối (đúng mục 5 Giai đoạn 1), nhưng vẫn nhận PAN — trái nguyên tắc "không nhận thông tin thẻ". | 3C (VNPay thay form thẻ) |
| Tailwind tải qua CDN | Không phù hợp production và cản trở CSP. | 4.1, 5.2 |
| Danh sách đơn staff không phân trang; `TransactionController` trả view không tồn tại | Nợ kỹ thuật thấy khi review. | 3G, 5.2 |
| CI chưa chạy trên GitHub | Cần push nhánh hoặc mở PR. | Khi merge |

## 5. Cách kiểm tra lại

```bash
./mvnw verify                                   # cần Docker đang chạy (Testcontainers)
docker compose up -d --build                    # http://localhost:8080 (hoặc cổng APP_PORT)
docker compose --profile monitoring up -d       # Grafana http://localhost:3000, Prometheus :9090
```

Tài khoản mẫu: `admin` / `staff` / `customer`, mật khẩu `Admin@123`. Email (đặt lại mật khẩu) xem ở Mailpit `http://localhost:8025`.

Kiểm tra tay nên làm: đăng nhập `customer` → thêm áo Adidas (đang giảm 10%) vào giỏ → tổng giỏ và checkout là 585.000 ₫ × số lượng; mở `/guest?sort=abc,desc` → trang vẫn hiển thị bình thường.

## 6. Việc cần quyết định

1. Merge `phase-2-infrastructure` vào `main` (và push để CI chạy lần đầu).
2. Các quyết định cho Giai đoạn 3–5 liệt kê cuối `docs/PHASE3-5_PLAN.md`.

## 7. Review độc lập và hoàn thiện (06/12/2026)

Nhánh `phase-2-completion`, đã merge vào `main`. Chạy lại `./mvnw clean verify` trên `main` trước khi sửa: **70/70** pass, khớp báo cáo.

| # | Vấn đề | Mức | Sửa | Test |
| :--- | :--- | :--- | :--- | :--- |
| 1 | `/actuator/**` nhận HTTP Basic bằng **tài khoản ứng dụng** (kể cả ADMIN). Đường này không qua rate limit và không đếm đăng nhập sai, nên đoán mật khẩu admin không giới hạn (mỗi lần thử còn tốn một lượt BCrypt-12 của server). | Cao | HTTP Basic chỉ chấp nhận tài khoản scrape `ACTUATOR_USERNAME/PASSWORD`; admin xem actuator bằng phiên đăng nhập trình duyệt. Không cấu hình tài khoản scrape thì Basic luôn bị từ chối. | `ActuatorSecurityIntegrationTest.applicationAdminAccountIsNotAcceptedOverHttpBasic` |
| 2 | MinIO API mở cổng 9000 trên **mọi** interface với mật khẩu root mặc định ai cũng biết: máy khác trong cùng mạng ghi/xóa được ảnh. | Trung bình | Chỉ bind `127.0.0.1`. | — (cấu hình compose) |
| 3 | Dependabot mở PR cho cả bản **major** (Spring Boot 4, POI 6, MySQL 9+/26, Redis 8, JDK 25…) — 19 nhánh trên GitHub, nhiều nhánh sẽ làm vỡ build. | Trung bình | Bỏ qua `semver-major` cho mọi hệ sinh thái; nâng major làm thủ công có kế hoạch. Các nhánh `dependabot/*` major đang mở nên đóng. | — |
| 4 | `User.updatedAt` khai báo `updatable = false` nên không bao giờ cập nhật (log cảnh báo `HHH000502` khi chạy test). | Thấp | Bỏ `updatable = false`. | — |
| 5 | Hạng mục còn thiếu của Giai đoạn 2: giỏ khách chưa đăng nhập. | — | `GuestCartService`: giỏ trong session (Redis) dạng `productId → quantity`, tối đa 50 sản phẩm, kiểm tra tồn kho; `/cart/add`, `/cart/cart-list`, `/cart/update`, `/cart/delete`, `/cart/count` mở cho khách; khi đăng nhập gộp vào `cart_item` (cộng dồn, chặn theo tồn kho), lỗi gộp không chặn đăng nhập. Checkout vẫn bắt đăng nhập. | `GuestCartIntegrationTest` (3 test) — *khi merge Giai đoạn 3, bản của Giai đoạn 3 thay thế bản này (xem `PHASE3_REPORT.md` mục 7)* |

Ghi nhận, chưa sửa: `RedisRateLimitBucketStore` mở kết nối Redis ngay khi khởi động (Redis chết lúc khởi động thì app không lên, dù khi chạy là fail-open) — chấp nhận được vì session cũng cần Redis.
