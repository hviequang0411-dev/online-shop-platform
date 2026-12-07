# Báo cáo Giai đoạn 3 — Nghiệp vụ sàn thương mại điện tử

> Ngày 07/12/2026 · Nhánh `phase-3-features` đã merge `--no-ff` vào `main` (commit `de3064a`, cùng phần hoàn thiện Giai đoạn 2) và **đã push** lên GitHub (`origin/main` = `de3064a`). Cách gỡ xung đột khi merge: mục 7.
> Thiết kế chi tiết: [ARCHITECTURE.md](ARCHITECTURE.md) mục 5. Kế hoạch gốc: [PHASE3-5_PLAN.md](PHASE3-5_PLAN.md).

## 1. Kết luận

Giai đoạn 3 hoàn thành đầy đủ các hạng mục nghiệp vụ cốt lõi từ **3A đến 3G**:

- Trên `main` sau merge: `./mvnw clean spotless:check verify` pass, **103/103** test trong 32 lớp test, 0 lỗi, 0 skip (MySQL 8 + Redis 7 thật qua Testcontainers); build ra jar. Trên nhánh trước merge: 102/102 — test thêm là `ActuatorSecurityIntegrationTest.applicationAdminAccountIsNotAcceptedOverHttpBasic` từ bước hoàn thiện Giai đoạn 2.
- `docker compose up -d --build` (chạy trên nhánh, trước merge) dựng và khởi động sạch toàn bộ stack với các migration `V1`–`V16` và dữ liệu mẫu `R__seed_sample_data.sql` (30 sản phẩm có ảnh, cây danh mục 2 cấp, 3 voucher mẫu `AURA10`/`AURA50K`/`FREESHIP`, đơn hoàn thành kèm đánh giá mẫu, 2 banner trang chủ).
- Các hạng mục tách riêng / bỏ qua theo quyết định đã chốt từ đầu: **3E-6 (Biến thể SKU)** được **để lại sau Giai đoạn 3** để tránh xáo trộn giỏ hàng, checkout, kho và import Excel trong phạm vi đợt này; **3H (Flash sale)** bỏ qua theo kế hoạch.

## 2. Đã làm

| # | Hạng mục | Kết quả & Migration | Kiểm chứng (commit) |
| :--- | :--- | :--- | :--- |
| 3A | State machine đơn hàng + lịch sử + `PaymentStatus` | Bổ sung `PaymentStatus` (`UNPAID`, `PAID`, `REFUND_PENDING`, `REFUNDED`), bảng `order_status_history`, tách luồng `PENDING → CONFIRMED → SHIPPING → DELIVERED → COMPLETED / RETURN_REQUESTED / RETURNED / REFUNDED`, hoàn kho/hoàn voucher một lần; UI timeline trên trang khách & staff (`V7`). | `OrderIdorAndStateMachineIntegrationTest` (`ebcd84a`) |
| 3B-1 | Sổ địa chỉ khách hàng | Bảng `user_address`, tối đa 1 địa chỉ mặc định/user, kiểm tra sở hữu tuyệt đối khi sửa/xóa/chọn lúc checkout (`V8`). | `AddressBookIntegrationTest` (`7b1991f`) |
| 3B-2 | Phí vận chuyển theo vùng & khối lượng | Interface `ShippingFeeCalculator` + `ZoneShippingFeeCalculator`, cấu hình kho `app.shipping.*`, trường `product.weight_grams` (`V9`). | `ZoneShippingFeeCalculatorTest` (`7095827`) |
| 3B-3 | Thiết kế lại hệ thống Voucher | Đổi bảng cũ thành `voucher_legacy`, tạo `voucher` mới (`PERCENT`, `FIXED`, `FREE_SHIPPING`), `voucher_usage`, cập nhật `used_count` nguyên tử qua `UPDATE ... WHERE`, hoàn lượt khi hủy/trả đơn, endpoint preview `/api/checkout/quote` (`V10`). | `VoucherServiceTest`, `ShippingAndVoucherPricingIntegrationTest` (`38488a6`) |
| 3B-4 | Idempotency khi đặt hàng | Thêm `order.idempotency_key` (`V11`), khóa đọc theo `(user, idempotency_key)` chống tạo trùng đơn khi double-click hoặc gửi lại request. | `CheckoutIdempotencyIntegrationTest` (`29f2881`) |
| 3B-5 | Chọn từng sản phẩm trong giỏ để checkout | `OrderRequest.cartItemIds` kiểm tra dòng giỏ thuộc user, chỉ tính tiền/trừ kho và xóa khỏi giỏ đúng các dòng đã chọn. | `SelectiveCartCheckoutIntegrationTest` (`a43d52c`) |
| 3B-6 | Giỏ hàng khách chưa đăng nhập trên Redis | `GuestCartService` lưu giỏ khách trên `HttpSession` (Spring Session Redis), tự động gộp vào giỏ DB (cộng dồn và chặn không vượt tồn kho) trong `authenticationSuccessHandler`. | `GuestCartIntegrationTest` (`f1aacfe`). Bước hoàn thiện Giai đoạn 2 cũng làm hạng mục này; khi merge giữ bản của Giai đoạn 3 (mục 7). |
| 3C | VNPay sandbox + IPN + tự hủy đơn quá hạn | Bỏ phương thức thẻ nội bộ; `VnPayGateway` ký HMAC-SHA512; `/api/payment/vnpay/ipn` là nguồn sự thật idempotent, `/payment/vnpay/return` chỉ hiển thị; xóa `card_full_name`, `expiry_month` (`V12`); `@SchedulerLock` hủy đơn online chưa thanh toán quá 30 phút và hoàn kho/voucher. | `VnPayAndAutoCancelIntegrationTest` (`945f1bd`) |
| 3D | Domain events, Transactional Outbox & Email | Phát `OrderPlacedEvent`, `OrderStatusChangedEvent`, `PaymentSucceededEvent`; listener `BEFORE_COMMIT` ghi `outbox_event`, `OutboxRelay` xử lý có retry; gửi email HTML Thymeleaf bất đồng bộ (`@Async`); xác thực email đăng ký (`PENDING_VERIFICATION` + rate limit gửi lại) (`V13`). | `OutboxAndEmailVerificationIntegrationTest` (`c3351a6`) |
| 3E-1..5 | Danh mục đa cấp, tìm kiếm `FULLTEXT`, SEO, gallery ảnh & mô tả dài | `category.parent_id`, `category.slug`, cache cây danh mục; `ProductSearchService` + `MySqlProductSearchService` (`search_text` không dấu gồm `đ → d` + chỉ mục `FULLTEXT` + lọc giá/danh mục/sao + gợi ý `/api/search/suggest`); `/p/{slug}-{id}` + `301` redirect từ URL cũ + OG meta + `sitemap.xml` + `robots.txt`; `product_image` + `ImageThumbnailService` (Thumbnailator); `description TEXT` (`V14`). | `VietnameseTextUtilsTest`, `ImageThumbnailServiceTest`, `CatalogSearchAndSeoIntegrationTest` (`176ffb6`) |
| 3F | Đánh giá sau mua hàng & tương tác sản phẩm | Bảng `product_review` unique `(order_id, product_id)`, chỉ chủ đơn `DELIVERED`/`COMPLETED` có chứa sản phẩm mới được đánh giá (`V15`); tự động tính lại `rating` & `review_count` khi thêm hoặc ẩn/hiện đánh giá; lọc có ảnh/theo sao; hoàn thiện `product/rating.html`; "Đã xem gần đây" (session tối đa 20) và "Sản phẩm tương tự" (cùng danh mục, khoảng giá ±30%). | `ProductReviewAndInteractionIntegrationTest` (`51759f3`) |
| 3G | Trang quản trị, Audit Log, Excel export & phân trang đơn staff | Dashboard Admin (Chart.js theo ngày/tuần/tháng chỉ tính đơn `PAID` không thuộc `CANCELLED`/`RETURNED`/`REFUNDED`, cache `adminDashboard` 60s), top sản phẩm, tỉ lệ hủy, cảnh báo sắp hết hàng; CRUD Voucher (`/admin/vouchers`), kiểm duyệt đánh giá (`/admin/reviews`), banner trang chủ (`/admin/banners` + hiển thị `/guest`); `audit_log` (`V16`) ghi ở service và tra cứu (`/admin/audit-logs`); xuất Excel `.xlsx` (`/admin/reports/orders.xlsx`); phân trang & lọc trạng thái `/staff/orders`. | `AdminDashboardAndManagementIntegrationTest` (`eb7ca0c`) |

### Smoke test Docker Compose

Chạy với `APP_PORT=8081 MYSQL_PORT=3307 MINIO_CONSOLE_PORT=9011 docker compose up -d --build`:

- Container `app` build xong và migrate sạch lên `v16` + seed `R__seed_sample_data.sql`.
- Endpoint công khai: `/actuator/health` **200**, `/guest` **200**, `/product/list?keyword=sony` **200**, `/product/detailproduct/1` **301** (`Location: /p/sp-1-1`), `/p/sp-1-1` **200**, `/sitemap.xml` **200**, `/robots.txt` **200**, `/api/search/suggest?q=sony` **200**.
- Bảo mật Actuator: `/actuator/prometheus` (ẩn danh) trả **401**.
- Đăng nhập `admin` / `Admin@123` (`POST /authority/signin` → **302**): `/admin/dashboard` **200**, `/admin/vouchers` **200**, `/admin/reviews` **200**, `/admin/banners` **200**, `/admin/audit-logs` **200**, `/staff/orders` **200**, `/account-list` **200**.

## 3. Lỗi phát hiện khi review và đã sửa

| Phát hiện | Ảnh hưởng | Sửa & Kiểm chứng |
| :--- | :--- | :--- |
| `/product/list` truyền thẳng `page` vào model trước khi chuẩn hóa và không bắt `NumberFormatException` trên `priceRange` | `page=-3` hiển thị số trang âm ở model; chuỗi `priceRange=invalid-range` gây lỗi 500 | Chuẩn hóa `PageParams.page`/`size` từ đầu handler và bỏ qua an toàn `priceRange` sai định dạng; thêm test hồi quy trong `CatalogSearchAndSeoIntegrationTest` (`4c8afdc`). |
| Cache `adminDashboard` chỉ bị evict khi staff chuyển trạng thái đơn | Trong tối đa 60 giây, đơn mới đặt (`checkout`) hoặc đơn vừa thanh toán VNPay (`markPaid`) chưa phản ánh ngay lên dashboard | Bổ sung `cacheEvictor.adminDashboardChanged()` sau commit ở `OrderServiceImpl.checkout`, `markPaid` và `transition` (`4c8afdc`). |
| `SalesStatisticsService` cũ tính tổng doanh thu cả đơn `UNPAID`, `CANCELLED`, `REFUNDED` | Số liệu ở `/staff/sales-statistics` lệch với `/admin/dashboard` | Thống nhất điều kiện `paymentStatus = PAID AND status NOT IN (CANCELLED, RETURNED, REFUNDED)` ở `SalesStatisticsService` (`eb7ca0c`). |
| Dòng `# syntax=docker/dockerfile:1.7` ở `Dockerfile` kích hoạt tải frontend từ `auth.docker.io` bị lỗi chứng chỉ TLS trong môi trường proxy local | `docker compose up -d --build` không dựng được image | Bỏ dòng `# syntax=docker/dockerfile:1.7` để dùng frontend BuildKit tích hợp sẵn của Docker Engine 29+ (vẫn giữ `--mount=type=cache`). |
| Khi merge: `authenticationSuccessHandler` gọi `GuestCartService.mergeIntoUserCart` không bắt lỗi | Lỗi khi gộp giỏ (ví dụ mất kết nối DB/Redis giữa chừng) làm **đăng nhập trả lỗi 500** dù mật khẩu đúng | Bọc `try/catch` + ghi log; giỏ khách vẫn nằm trong session để thử lại lần sau (`de3064a`). |

## 4. Quyết định kỹ thuật đã tự chọn

1. **Giữ cột thẻ lịch sử và tách trạng thái thanh toán**: giữ `card_last4`, `card_brand` (nullable) trong `transaction` cho bản ghi cũ và xóa hoàn toàn `card_full_name`, `expiry_month` cùng mọi form/API nhận số thẻ; tách `PaymentStatus` khỏi `OrderStatus` để hỗ trợ hủy/trả đơn đã thu tiền (`REFUND_PENDING` → `REFUNDED`).
2. **Đổi tên bảng voucher cũ**: giữ dữ liệu cũ qua `RENAME TABLE voucher TO voucher_legacy` trong `V10__redesign_voucher.sql` thay vì xóa bảng.
3. **Tìm kiếm tiếng Việt qua abstraction `ProductSearchService`**: triển khai `MySqlProductSearchService` bằng `search_text` + `FULLTEXT` ngay trên MySQL 8 (kèm `LIKE` fallback cho token ngắn < 3 ký tự), sẵn sàng thay bằng Elasticsearch/OpenSearch ở tầng `Service` mà không đụng controller.
4. **Phân quyền kiểm duyệt & phạm vi Audit Log**: mở `/admin/reviews/**` cho `STAFF` và `ADMIN` để nhân viên vận hành hỗ trợ duyệt đánh giá, các màn `/admin/**` còn lại (`dashboard`, `vouchers`, `banners`, `audit-logs`, xuất Excel) chỉ dành cho `ADMIN`; ghi `audit_log` tại tầng service cho mọi thao tác nhạy cảm (đổi role/trạng thái user, đổi trạng thái đơn, sửa/nhập hàng sản phẩm, voucher, review, banner).
5. **Tạm hoãn biến thể SKU (3E-6)**: để sau Giai đoạn 3 theo đúng lựa chọn đã chốt trong prompt do tác động xuyên suốt giỏ hàng, checkout, tồn kho và import Excel.

## 5. Chưa làm / còn tồn đọng

| Hạng mục | Ghi chú | Hướng xử lý |
| :--- | :--- | :--- |
| Biến thể SKU (**3E-6**) | Chưa triển khai trong Giai đoạn 3 (giữ đúng phạm vi 3A–3G ổn định) | Làm ở đợt nâng cấp riêng hoặc sau Giai đoạn 5. |
| Flash sale (**3H**) | Bỏ qua theo đầu bài | — |
| Tailwind CDN & Chart.js CDN | Toàn bộ template vẫn tải Tailwind CSS qua CDN và Admin Dashboard tải Chart.js qua CDN, chưa có layout chung | **Giai đoạn 4** (build Tailwind CLI lúc Maven build, Layout Dialect, HTMX, helper `#money`). |
| `TransactionController` cũ & Bean Validation toàn diện | `TransactionController` vẫn còn endpoint trả view cũ; một số màn quản trị (`ProductController.updateProduct`) còn bind thẳng entity | **Giai đoạn 5** (dọn endpoint chết, chuyển `ProductUpdateDto`, N+1 tests, index/EXPLAIN, CSP/security headers, k6, Railway deploy docs). |
| `POST /transactions/create` đánh dấu đơn đã thanh toán bằng tay | Không phải endpoint "chết": STAFF/ADMIN gọi được, tạo giao dịch `SUCCESS` và gọi `markPaid` mà không qua VNPay, không ghi `audit_log`. | **Giai đoạn 5**: xóa, hoặc giữ thành "ghi nhận thanh toán thủ công" chỉ cho ADMIN, bắt buộc lý do và ghi `audit_log`. |
| Test giỏ khách mỏng | `GuestCartIntegrationTest` còn 1 test gộp chung luồng thêm → sửa → đăng nhập → gộp; chưa kiểm riêng: từ chối số lượng vượt tồn kho, xóa dòng, khách vẫn bị bắt đăng nhập khi checkout. | Bổ sung khi làm HTMX giỏ hàng ở **Giai đoạn 4**. |
| `docker compose up` sau merge | Smoke test ở mục 2 chạy trên nhánh trước merge; chưa chạy lại trên `main`. | Chạy lại một lần trước khi deploy. |

## 6. Cách kiểm tra lại

```bash
./mvnw -B -ntp clean spotless:check verify   # giống CI; cần Docker đang chạy. Lỗi format thì sửa bằng ./mvnw spotless:apply
                                           # Windows: .\mvnw.cmd -B -ntp clean spotless:check verify
docker compose up -d --build             # hoặc đặt APP_PORT=8081 nếu cổng 8080 đã bận
```

- Tài khoản mẫu chỉ dùng cho dev/compose (mật khẩu chung `Admin@123`, đổi ngay nếu đưa lên môi trường thật): `admin` (`ADMIN`), `staff` (`STAFF`), `customer` (`CUSTOMER`).
- Voucher mẫu: `AURA10` (giảm 10% tối đa 50.000₫, đơn từ 200.000₫), `AURA50K` (giảm 50.000₫, đơn từ 300.000₫), `FREESHIP` (miễn phí vận chuyển tới 35.000₫, đơn từ 150.000₫).
- Mailpit (`http://localhost:8025`): xem email xác thực tài khoản đăng ký mới, email đặt lại mật khẩu, xác nhận đơn hàng, cập nhật trạng thái và xác nhận thanh toán.

## 7. Merge vào `main` (07/12/2026)

Nhánh `phase-3-features` được tạo từ `main` **trước** bước hoàn thiện Giai đoạn 2 (`PHASE2_REPORT.md` mục 7), nên merge xung đột ở 4 file:

| File | Xử lý |
| :--- | :--- |
| `GuestCartService`, `CartController`, `GuestCartIntegrationTest` | Hai bên cùng làm giỏ khách. Giữ bản Giai đoạn 3 vì đã gắn với chọn sản phẩm để checkout (3B-5); bỏ `CartItemService.mergeGuestCart` của Giai đoạn 2 vì không còn dùng. |
| `SecurityConfig` | Giữ bản sửa actuator của Giai đoạn 2: HTTP Basic chỉ nhận tài khoản scrape `ACTUATOR_USERNAME/PASSWORD`, không nhận tài khoản web (đường Basic không có rate limit và không đếm đăng nhập sai). Bọc `try/catch` cho bước gộp giỏ khi đăng nhập (mục 3). Bỏ danh sách `permitAll` `/cart/**` bị trùng. |

Tài liệu được chỉnh cùng lúc merge: README và ARCHITECTURE ghi rõ quy tắc HTTP Basic của actuator; ARCHITECTURE sửa danh sách migration thành `V1`–`V16`; PHASE3-5_PLAN và PHASE2_REPORT cập nhật mục giỏ khách theo bản được giữ.

Kiểm tra nhanh khi review: VNPay IPN xác thực chữ ký HMAC-SHA512 bằng so sánh hằng thời gian, đối chiếu số tiền với `grand_total`, khóa dòng đơn (`findByIdForUpdate`), bỏ qua giao dịch trùng và đơn không còn `PENDING` — khớp mô tả 3C.
