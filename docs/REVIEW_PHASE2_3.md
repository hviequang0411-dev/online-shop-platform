# Kết quả review Giai đoạn 2 và Giai đoạn 3

> Ngày 07/12/2026 · Review trên `main` tại commit `8e39485` (đã push, trùng `origin/main`).
> Báo cáo của từng giai đoạn: [PHASE2_REPORT.md](PHASE2_REPORT.md), [PHASE3_REPORT.md](PHASE3_REPORT.md).

## 1. Kết luận

`main` build sạch và đạt định nghĩa hoàn thành của cả hai giai đoạn. Các lỗi review tìm thấy đã sửa xong. Các vấn đề còn mở A, B, C, D, F và việc bind entity trong `ProductController.updateProduct` đã sửa trên nhánh `phase-2-3-fixes` (mục 4); chỉ còn các tồn đọng đã có kế hoạch cho Giai đoạn 4–5.

## 2. Kết quả build `main`

| Bước | Lệnh | Kết quả |
| :--- | :--- | :--- |
| Format | `./mvnw clean spotless:check` | Pass |
| Test | `./mvnw verify` (MySQL 8 + Redis 7 qua Testcontainers) | **103/103** pass, 0 lỗi, 0 skip, 32 lớp test |
| Đóng gói | `./mvnw verify` | Ra `target/M_BL5_G1_SU25-0.0.1-SNAPSHOT.jar` |
| Docker image | `docker build .` | Thành công, image ~375 MB |
| Compose | `docker compose --profile monitoring config` | Hợp lệ |

Chưa làm: xem kết quả CI trên GitHub Actions (máy review không có `gh`).

### Smoke test `docker compose up` trên `main`

Chạy `APP_PORT=8081 MYSQL_PORT=3307 MINIO_CONSOLE_PORT=9011 APP_BASE_URL=http://localhost:8081 docker compose up -d --build` (cổng 8080, 3306, 9001 đang bị dịch vụ khác trên máy dùng). Volume MySQL có sẵn từ lần chạy trước nên Flyway báo schema đã ở `V16`, không có migration mới; app khởi động trong ~87 giây, cả 5 service `healthy`, log không có dòng `ERROR`.

| Nhóm | Kết quả |
| :--- | :--- |
| Trang công khai | `/actuator/health`, `/guest`, `/product/list?keyword=sony`, `/sitemap.xml`, `/robots.txt`, `/api/search/suggest` → 200; `/product/detailproduct/1` → 301 sang `/p/sp-1-1` → 200 |
| Ảnh | Ảnh seed `/uploads/*.jpg` và ảnh upload trên MinIO `localhost:9000` → 200 `image/jpeg` |
| Tìm kiếm tiếng Việt | `noi chien` / `nồi chiên`, `gao` / `gạo` cho cùng kết quả |
| Giỏ khách | Khách thêm 2 sản phẩm → `/cart/count` = 2 → đăng nhập `customer` → giỏ đã gộp vào `cart_item` (kiểm tra trong DB) |
| Phân quyền | Khách: `/checkout`, `/account-list`, `/admin/dashboard` → chuyển trang đăng nhập; `customer` vào `/admin/dashboard` → 403 |
| Admin | `/account-list`, `/admin/dashboard`, `/admin/vouchers`, `/admin/reviews`, `/admin/banners`, `/admin/audit-logs`, `/staff/orders` → 200; `/admin/reports/orders.xlsx` → file `.xlsx` |
| Actuator | Ẩn danh → 401; tài khoản scrape (HTTP Basic) → 200; `admin` qua HTTP Basic → **401** (đúng bản sửa); admin qua phiên đăng nhập → 200; Prometheus target `up`; có metric `shop_*` |
| Khác | Header `X-Request-Id` có trên mọi phản hồi; Mailpit `:8025` → 200 |

## 3. Lỗi tìm thấy khi review và đã sửa

### Giai đoạn 2

| # | Vấn đề | Mức | Đã sửa |
| :--- | :--- | :--- | :--- |
| 1 | `/actuator/**` nhận HTTP Basic bằng tài khoản web, kể cả ADMIN. Đường này không qua rate limit và không đếm đăng nhập sai, nên đoán mật khẩu admin không giới hạn. | Cao | HTTP Basic chỉ nhận tài khoản scrape `ACTUATOR_USERNAME/PASSWORD`; admin xem actuator bằng phiên đăng nhập. Có test. |
| 2 | MinIO mở cổng 9000 cho mọi máy trong mạng với mật khẩu root mặc định. | Trung bình | Chỉ bind `127.0.0.1`. |
| 3 | Dependabot mở PR cho cả bản nâng cấp lớn (Spring Boot 4, POI 6, Redis 8, JDK 25…), dễ làm vỡ build. | Trung bình | Bỏ qua `semver-major`. |
| 4 | `User.updatedAt` không bao giờ được cập nhật. | Thấp | Bỏ `updatable = false`. |
| 5 | Hạng mục còn thiếu: giỏ hàng khách chưa đăng nhập. | — | Đã làm; khi merge giữ bản của Giai đoạn 3. |

### Khi merge Giai đoạn 3

| # | Vấn đề | Mức | Đã sửa |
| :--- | :--- | :--- | :--- |
| 6 | Hai giai đoạn cùng làm giỏ khách, xung đột ở 4 file. | — | Giữ bản Giai đoạn 3 (đã gắn với chọn sản phẩm để checkout); giữ bản sửa actuator của Giai đoạn 2. |
| 7 | Gộp giỏ khách khi đăng nhập không bắt lỗi: nếu gộp hỏng thì đăng nhập trả lỗi 500 dù mật khẩu đúng. | Trung bình | Bọc `try/catch` + log; giỏ khách vẫn giữ trong session. |
| 8 | Tài liệu lệch với code: quy tắc HTTP Basic của actuator, danh sách migration (`V1`–`V6` thay vì `V1`–`V16`), trạng thái merge/push trong báo cáo Giai đoạn 3, lệnh kiểm tra dùng `spotless:apply` (tự sửa nên không bắt được lỗi format). | Thấp | Đã sửa trong README, ARCHITECTURE, PHASE2_REPORT, PHASE3_REPORT, PHASE3-5_PLAN. |

## 4. Vấn đề còn mở sau review — đã sửa (nhánh `phase-2-3-fixes`)

| # | Vấn đề | Mức | Cách sửa |
| :--- | :--- | :--- | :--- |
| A | `POST /transactions/create` đánh dấu đơn đã thanh toán bằng tay (STAFF/ADMIN, không qua VNPay, không ghi `audit_log`). | Cao | Xóa `TransactionController`, `TransactionDTO` và các hàm tạo giao dịch thủ công trong `TransactionServiceImpl`; bỏ matcher `/transactions/**`. Đơn chỉ thành `PAID` qua IPN VNPay có chữ ký. Có test endpoint không còn tồn tại. |
| B | Race của `per_user_limit` voucher. | ~~Trung bình~~ → Thấp | **Review đánh giá quá mức:** `OrderServiceImpl.checkout` khóa dòng user (`findByIdForUpdate`) ngay đầu transaction, nên hai checkout của cùng khách vốn đã chạy tuần tự. Vẫn thêm lần đếm lại bằng `SELECT ... FOR SHARE` sau khi `claimUsage` khóa dòng voucher, để `VoucherService` tự đúng mà không phụ thuộc người gọi. Test 2 checkout song song cùng khách (mỗi đơn một dòng giỏ khác nhau) → đúng 1 đơn dùng voucher, đơn kia báo hết lượt. |
| C | Test giỏ khách mỏng. | Thấp | Thêm test: từ chối vượt tồn kho / hết hàng, xóa dòng, bắt đăng nhập khi `/checkout` và `/checkout/create`. |
| D | `RedisRateLimitBucketStore` kết nối Redis lúc khởi động. | Thấp | Kết nối lazy ở lần dùng đầu; kết nối hỏng thì fail-open và chờ 5 giây mới thử lại. Có test với Redis không tới được. |
| F | Slug seed `sp-N`. | Thấp | `ProductSlugBackfill` (chạy khi app sẵn sàng, idempotent) sinh slug theo tên và `search_text` không dấu cho các dòng còn `sp-<id>`; link cũ vẫn 301 về URL chuẩn. Seed không còn ghi đè slug thật bắt đầu bằng `sp-`. |
| E1 | `ProductController.updateProduct` bind thẳng entity. | Trung bình | Thực tế controller chỉ chép các field đã liệt kê nên chưa phải mass assignment, nhưng **không validate**: giảm giá > 100% cho giá bán âm, số lượng âm vẫn nhận, giá rỗng → 500; lỗi trả view `error` không có template. Chuyển sang `ProductUpdateForm` có Bean Validation, báo lỗi trên trang sửa, sản phẩm không tồn tại → 404. |

Kết quả sau sửa: `./mvnw clean spotless:check verify` → **110/110** test pass, 35 lớp test.

### Còn lại (đã có kế hoạch)

Tailwind và Chart.js tải qua CDN (Giai đoạn 4); biến thể SKU 3E-6 (để sau); Bean Validation cho các form còn lại (`OrderRequest`, đăng ký, hồ sơ, voucher), CSP/security headers (Giai đoạn 5). Theo `PHASE3-5_PLAN.md`.

## 5. Điểm đã kiểm tra và đạt

- **Phân quyền:** `/admin/**` chỉ ADMIN; `/admin/reviews/**` cho STAFF và ADMIN; `/actuator/**` trừ `health` chỉ ADMIN.
- **VNPay IPN:** xác thực chữ ký HMAC-SHA512 bằng so sánh hằng thời gian, đối chiếu số tiền với `grand_total`, khóa dòng đơn, bỏ qua giao dịch trùng và đơn không còn `PENDING`. Endpoint là GET nên không cần miễn CSRF.
- **Voucher (giới hạn tổng):** trừ lượt bằng `UPDATE ... WHERE used_count < usage_limit`, hoàn lượt khi hủy/trả đơn.
- **Idempotency đặt hàng:** có ràng buộc `UNIQUE (customer_id, idempotency_key)` ở database.
- **Đánh giá sản phẩm:** chỉ chủ đơn ở trạng thái `DELIVERED`/`COMPLETED` có chứa sản phẩm mới được đánh giá.
- **XSS:** không template nào dùng `th:utext`.
- **Hạ tầng Giai đoạn 2:** session trên Redis hủy được trên mọi instance khi khóa tài khoản; cache xóa sau commit; correlation id chỉ nhận chuỗi an toàn; image chạy bằng user không phải root.

## 6. Việc nên làm tiếp

1. Push `main` và xem CI trên GitHub Actions.
2. Tiếp tục Giai đoạn 4 theo `PHASE3-5_PLAN.md`.
