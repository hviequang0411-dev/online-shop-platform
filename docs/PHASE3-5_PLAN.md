# Kế hoạch Giai đoạn 3 – 5

> Viết ngày 06/12/2026, sau khi hoàn tất Giai đoạn 2 (nhánh `phase-2-infrastructure`). Chưa có code nào cho các giai đoạn này.
> Phạm vi gốc: `docs/UPGRADE_PROMPT.md`. Tài liệu này chia phạm vi đó thành các hạng mục có thứ tự, dựa trên hiện trạng code, để triển khai và review từng phần.

## 0. Hiện trạng code liên quan (đã kiểm tra)

Những điểm dưới đây quyết định thứ tự và cách làm; mỗi điểm là code đang có, không phải giả định.

| Chủ đề | Hiện trạng | Hệ quả cho kế hoạch |
| :--- | :--- | :--- |
| Trạng thái đơn | `OrderStatus` chỉ có `PENDING, PROCESSING, DELIVERED, CANCELLED`; bảng chuyển nằm cứng trong `OrderServiceImpl`; không có lịch sử, không có trạng thái thanh toán riêng. | State machine đầy đủ phải làm **đầu tiên**: thanh toán online, tự hủy đơn, đánh giá (chỉ đơn đã giao) và email đều dựa vào nó. |
| Thanh toán | Trang `/payment` vẫn cho khách **nhập số thẻ lên server** (`TransactionDTO.cardNumber`), server chỉ cắt lấy 4 số cuối rồi ghi giao dịch `SUCCESS` — không có cổng thanh toán thật. | Vi phạm nguyên tắc "không bao giờ nhận thông tin thẻ". VNPay sandbox thay thế hoàn toàn form thẻ; `CREDIT_CARD`/`DEBIT_CARD` bị bỏ. |
| Voucher | Entity `Voucher` gắn cứng 1 khách + 1 sản phẩm (`customer_id`, `product_id` NOT NULL), chỉ có `discount_amount`, `is_used`; không được dùng ở đâu. | Thiết kế lại bảng (migration), không cố tái sử dụng cấu trúc cũ. |
| Giá | `PricingService.calculate(subtotal, discount, shippingFee)` đã nhận discount/phí ship nhưng mọi nơi đang truyền 0. | Voucher và phí vận chuyển chỉ cần cấp số liệu vào `PricingService`, không đổi công thức thuế. |
| Địa chỉ | Có `UserAddress` (chưa có cờ mặc định, chưa có màn hình). Checkout gán cứng `districtName = "District"`. | Sổ địa chỉ dùng lại bảng `user_address`; dữ liệu hành chính 2 cấp (tỉnh – phường) nên bỏ cột quận hoặc để trống có chủ đích. |
| Sản phẩm | Không có `slug`, `weight`, danh mục cha, bảng ảnh; `description` chỉ `VARCHAR(255)`; có sẵn cột `rating`, `review_count` nhưng không có bảng đánh giá; template `product/rating.html` đã có. | Mỗi tính năng catalog cần một migration riêng. |
| Giỏ hàng | Người đã đăng nhập: bảng `cart_item`. Khách chưa đăng nhập: giỏ trong session (Redis) `productId → quantity`, gộp vào `cart_item` khi đăng nhập — đã làm (`GuestCartService`); khi merge, giữ bản của Giai đoạn 3 (xem `PHASE3_REPORT.md` mục 7). | 3B-5 (chọn sản phẩm để thanh toán) cần xử lý cả hai loại giỏ. |
| Giao diện | Template dùng **Tailwind qua CDN** (`cdn.tailwindcss.com`) + `theme.css`, không dùng Bootstrap; header/footer/breadcrumb đã tách trong `component/`. | Giai đoạn 4 cần chốt lại lựa chọn CSS (xem mục 4.1). CSP ở Giai đoạn 5 phụ thuộc việc bỏ CDN script này. |
| Nợ kỹ thuật thấy khi review | `StaffOrderService.getAllOrders()` = `findAll()` không phân trang; `TransactionController` trả về view `transaction-list`/`transaction-detail` **không tồn tại**; `ProductController.updateProduct` bind thẳng entity `Product` từ form (mass assignment); `OrderRequest` không có Bean Validation. | Đưa vào Giai đoạn 5 (hiệu năng/bảo mật), trừ khi hạng mục Giai đoạn 3 đụng tới thì sửa luôn. |

Ký hiệu cỡ việc: **S** ≈ vài giờ, **M** ≈ 1–2 ngày, **L** ≈ 3–5 ngày cho một người quen code base (ước lượng thô, dùng để so sánh tương đối).

---

## Giai đoạn 3 — Nâng cấp tính năng

Thứ tự dưới đây khác thứ tự trong `UPGRADE_PROMPT.md` (3.1 → 3.7) có chủ đích: làm trước những phần mà phần sau phụ thuộc. Mỗi hạng mục là một nhóm commit, có migration Flyway, test và giao diện, và `./mvnw verify` phải pass trước khi sang hạng mục kế.

### 3A. State machine đơn hàng + trạng thái thanh toán (nền cho mọi thứ khác) — **M**

- `OrderStatus`: `PENDING → CONFIRMED → SHIPPING → DELIVERED → COMPLETED`; `CANCELLED` từ `PENDING`/`CONFIRMED`; nhánh `DELIVERED → RETURN_REQUESTED → RETURNED → REFUNDED` (hoặc `RETURN_REQUESTED → COMPLETED` khi từ chối trả hàng). Bảng chuyển đặt trong enum, có nhãn tiếng Việt.
- Quyền: STAFF/ADMIN được mọi bước hợp lệ; khách (chủ đơn) chỉ được **hủy khi `PENDING`**, **xác nhận đã nhận hàng** và **yêu cầu trả hàng** khi `DELIVERED`; hệ thống (job, callback cổng thanh toán) có đường riêng `changeOrderStatusBySystem`.
- `PaymentStatus` tách khỏi trạng thái đơn: `UNPAID, PAID, REFUND_PENDING, REFUNDED`; COD chuyển `PAID` khi `DELIVERED`; đơn đã trả tiền bị hủy/trả hàng → `REFUND_PENDING`.
- Bảng `order_status_history` (ai đổi, từ/đến, ghi chú, thời điểm); hoàn kho khi `CANCELLED` và `RETURNED`; khóa dòng đơn (`findByIdForUpdate`) khi đổi trạng thái.
- Migration `V7__order_state_machine.sql`: `PROCESSING → CONFIRMED`, thêm `payment_status`, `paid_at` (đơn có giao dịch `SUCCESS` → `PAID`), tạo bảng lịch sử và nạp mốc "Đặt hàng" cho đơn cũ.
- Giao diện: timeline trên trang chi tiết đơn của khách (như Shopee), nút hành động theo trạng thái; trang staff hiển thị các bước kế tiếp hợp lệ.
- Test: mọi bước hợp lệ/không hợp lệ theo từng vai trò; hoàn kho đúng 1 lần; lịch sử ghi đủ; COD/online đổi `payment_status` đúng.
- Ghi chú: đã có bản nháp phần này (enum, entity lịch sử, `V7`, phần service) nằm trong `git stash` — `stash@{0}` "phase-3 WIP: order state machine", **chưa biên dịch, chưa có test**; có thể dùng làm điểm xuất phát hoặc bỏ.

### 3B. Giỏ hàng & checkout — **L**

1. **Sổ địa chỉ** (S): thêm `is_default`, `label` vào `user_address`; CRUD ở `/profile/addresses`; checkout chọn địa chỉ có sẵn hoặc nhập mới (tùy chọn lưu). Bỏ `districtName = "District"`.
2. **Phí vận chuyển** (S): interface `ShippingFeeCalculator`; implementation mặc định theo vùng (nội thành tỉnh kho / cùng miền / khác miền) và cân nặng (thêm `product.weight_grams`, mặc định 500 g); ngưỡng miễn phí ship cấu hình được. Để sẵn chỗ cho `GhnShippingFeeCalculator` (sandbox, bật bằng cấu hình) nhưng không bắt buộc.
3. **Voucher** (M): thiết kế lại bảng `voucher` (`code`, `type` = `PERCENT | FIXED | FREE_SHIPPING`, `value`, `max_discount`, `min_order_amount`, `usage_limit`, `per_user_limit`, `used_count`, `starts_at`, `expires_at`, `active`) + bảng `voucher_usage(voucher_id, user_id, order_id)`. Áp dụng ở checkout qua `VoucherService` → `PricingService`. Trừ lượt dùng bằng `UPDATE ... WHERE used_count < usage_limit` trong cùng transaction với đơn; hủy đơn trả lại lượt. Bảng cũ không có dữ liệu dùng được — migration đổi tên bảng cũ thành `voucher_legacy` thay vì xóa, theo nguyên tắc không phá dữ liệu.
4. **Idempotency key** (S): form checkout sinh UUID ẩn; cột `order.idempotency_key` + unique `(customer_id, idempotency_key)`; gửi trùng → trả về đơn đã tạo thay vì tạo đơn mới. Test 2 request song song cùng key → 1 đơn.
5. **Chọn sản phẩm để thanh toán** (S): checkbox trong giỏ; `OrderRequest.cartItemIds`; checkout chỉ trừ kho và xóa các dòng đã chọn.
6. ~~**Giỏ khách chưa đăng nhập + gộp khi đăng nhập**~~ — **đã xong** (`GuestCartService#mergeIntoUserCart`, gọi trong `SecurityConfig` success handler, test `GuestCartIntegrationTest`).

Test: tổng tiền có voucher + phí ship khớp ở giỏ / checkout / chi tiết đơn; voucher hết lượt khi 2 đơn đặt đồng thời; idempotency.

### 3C. Thanh toán VNPay sandbox + tự hủy đơn — **M**

- Bỏ form thẻ và `CREDIT_CARD`/`DEBIT_CARD`; phương thức còn `CASH_ON_DELIVERY`, `VNPAY` (và để sẵn interface `PaymentGateway` cho `MOMO` sau).
- `VnPayGateway`: tạo URL thanh toán ký HMAC-SHA512; endpoint return (chỉ hiển thị kết quả) và **IPN** (nguồn sự thật): kiểm tra chữ ký, số tiền, mã đơn; xử lý idempotent (IPN gửi lại không ghi 2 lần); cập nhật `payment_status` qua `markPaid`. Bảng `transaction` lưu `gateway`, `gateway_txn_ref`, `response_code`, unique trên `gateway_txn_ref`.
- Migration xóa các cột thẻ còn lại (`card_full_name`, `card_last4`, `card_brand`, `expiry_month`) sau khi đổi giao diện — hoặc giữ lại cho giao dịch lịch sử, tùy quyết định ở mục "Cần quyết định".
- Job `@Scheduled` mỗi phút: đơn online `PENDING` + `UNPAID` quá 30 phút → `CANCELLED` (hệ thống), hoàn kho, trả lượt voucher. Dùng ShedLock (bảng `shedlock`) để chỉ một instance chạy khi scale ngang.
- Cấu hình `VNPAY_TMN_CODE`, `VNPAY_HASH_SECRET`, `VNPAY_PAY_URL`, `VNPAY_RETURN_URL` qua biến môi trường; thiếu cấu hình thì ẩn phương thức VNPay thay vì lỗi.
- Test: chữ ký sai/số tiền sai bị từ chối; IPN gửi 2 lần; đơn quá hạn bị hủy và hoàn kho; đơn đã trả tiền không bị hủy.

### 3D. Domain events, outbox, email — **M**

- Sự kiện: `OrderPlacedEvent`, `OrderStatusChangedEvent`, `PaymentSucceededEvent`, phát bằng `ApplicationEventPublisher` trong service.
- Outbox: listener `@TransactionalEventListener(phase = BEFORE_COMMIT)` ghi bảng `outbox_event` (cùng transaction với dữ liệu nghiệp vụ); `OutboxRelay` `@Scheduled` đọc các dòng chưa xử lý, gọi handler, đánh dấu đã xử lý, thử lại có giới hạn. Đây là điểm cắm sau này để đẩy sang Kafka/RabbitMQ mà không đổi chỗ phát sự kiện.
- Email Thymeleaf gửi bất đồng bộ (`@Async` với thread pool riêng): xác nhận đơn, đổi trạng thái, thanh toán thành công; chuyển email đặt lại mật khẩu sang template.
- Xác thực email khi đăng ký: token một lần, tài khoản `PENDING_VERIFICATION` chưa đăng nhập được; gửi lại có rate limit.
- Test: rollback transaction → không có outbox/email; relay xử lý mỗi sự kiện đúng 1 lần; xem email trong Mailpit khi chạy compose.

### 3E. Danh mục, tìm kiếm, SEO, ảnh — **L** (biến thể SKU tách riêng 3E-6)

1. **Danh mục nhiều cấp + breadcrumb** (S): `category.parent_id`, `slug`; lọc theo danh mục gồm cả danh mục con; cache `categories` dạng cây.
2. **Tìm kiếm** (M): interface `ProductSearchService`; implementation MySQL: cột `search_text` (tên + thương hiệu + mô tả, đã bỏ dấu tiếng Việt, xử lý cả `đ → d`) + chỉ mục `FULLTEXT`; lọc giá / danh mục / thương hiệu / số sao; sắp xếp mới nhất, bán chạy, giá; gợi ý từ khóa `/api/search/suggest`. Ghi trong ARCHITECTURE cách thay bằng Elasticsearch/OpenSearch.
3. **SEO** (S): `product.slug`; URL `/p/{slug}-{id}` (URL cũ chuyển hướng 301); thẻ meta + Open Graph; `sitemap.xml`, `robots.txt`.
4. **Gallery + thumbnail** (M): bảng `product_image(product_id, url, sort_order)`; khi upload tạo thumbnail (Thumbnailator) qua `StorageService`; trang chi tiết có gallery.
5. **Mô tả dài** (S): `description` → `TEXT`.
6. **Biến thể SKU** (L, có thể làm sau cùng của 3E): bảng `product_variant(sku, option_values, price, sale_price, quantity, image_url)`; `cart_item`, `order_detail` thêm `variant_id` và snapshot tên biến thể; trừ kho theo biến thể. Đụng vào giỏ, checkout, kho, import Excel — nên làm khi các phần trên đã ổn định.

### 3F. Đánh giá & tương tác — **M**

- Bảng `product_review(product_id, user_id, order_id, rating 1–5, content, image_url, hidden, created_at)`, unique `(order_id, product_id)`; chỉ chủ đơn `DELIVERED`/`COMPLETED` có chứa sản phẩm mới được đánh giá. Hoàn thiện backend cho `product/rating.html`.
- Cập nhật `product.rating`, `review_count` khi thêm/ẩn đánh giá; phân bố sao, lọc "có ảnh", phân trang.
- "Đã xem gần đây" (danh sách id trong session, tối đa 20) và "sản phẩm tương tự" (cùng danh mục, khoảng giá ±30%).
- Test: người chưa mua / đơn chưa giao bị từ chối; không đánh giá 2 lần; điểm trung bình đúng sau khi ẩn.

### 3G. Trang quản trị — **L**

- Dashboard (Chart.js): doanh thu theo ngày/tuần/tháng (chỉ đơn `PAID`, trừ hoàn tiền), top sản phẩm, tỉ lệ hủy, đơn chờ xử lý, cảnh báo sắp hết hàng. Truy vấn tổng hợp bằng SQL, cache ngắn hạn.
- Quản lý voucher, kiểm duyệt đánh giá (ẩn/hiện), banner trang chủ.
- **Audit log**: bảng `audit_log(actor_id, action, entity_type, entity_id, detail JSON, ip, created_at)`; ghi ở tầng service cho thao tác admin/staff (đổi role/khóa tài khoản, sửa giá/tồn kho, đổi trạng thái đơn, voucher, ẩn đánh giá); màn hình tra cứu có lọc.
- Xuất Excel báo cáo doanh thu / đơn hàng (Apache POI đã có).
- Danh sách đơn staff có phân trang + lọc trạng thái (thay `findAll()`).

### 3H. (Tùy chọn) Flash sale — **L**

Khung giờ + giá khuyến mãi + giới hạn số lượng; trừ suất bằng Redis Lua script nguyên tử rồi đồng bộ DB qua outbox; giới hạn mỗi khách. Chỉ làm khi 3A–3G xong.

**Hoàn thành Giai đoạn 3 khi:** các mục 3A–3G đạt tiêu chí ở `UPGRADE_PROMPT.md` (migration + test + giao diện), `docker compose up` chạy được với seed có voucher/đánh giá mẫu, ARCHITECTURE cập nhật bảng công nghệ mới (ShedLock, Thumbnailator, Chart.js, VNPay).

---

## Giai đoạn 4 — Giao diện & trải nghiệm

### 4.1 Quyết định trước khi làm

`UPGRADE_PROMPT.md` ghi "Bootstrap 5 nhất quán", nhưng toàn bộ template hiện dùng Tailwind (CDN). Đề xuất: **giữ Tailwind, nhưng build CSS lúc build** (Tailwind standalone CLI chạy qua `frontend-maven-plugin` hoặc `exec-maven-plugin`, quét `templates/**/*.html`, xuất `static/css/app.css`) và bỏ `cdn.tailwindcss.com`. Lý do: viết lại ~40 template sang Bootstrap tốn công mà không thêm giá trị; Tailwind CDN không dành cho production (tải trình biên dịch JS ở mỗi trang) và chặn việc bật CSP chặt ở Giai đoạn 5. Nếu vẫn muốn Bootstrap thì cần cập nhật lại prompt.

### 4.2 Hạng mục

1. **Layout chung** (M): Thymeleaf Layout Dialect, một `layout/main.html` (head, header, footer, flash message, breadcrumb) cho trang khách và `layout/admin.html` cho staff/admin; chuyển dần từng trang.
2. **Design tokens** (S): `theme.css` giữ biến màu/khoảng cách/font/bo góc; cấu hình Tailwind đọc cùng token để không có hai nguồn màu.
3. **Mobile-first** (M): duyệt các trang chính ở 375 px / 768 px / 1280 px: trang chủ, danh sách, chi tiết, giỏ, checkout, đơn hàng, đăng nhập; menu thu gọn, nút đủ lớn để chạm.
4. **Tương tác không reload** (M): HTMX cho thêm vào giỏ (cập nhật badge số lượng), đổi số lượng/xóa trong giỏ, yêu thích, áp voucher ở checkout. Controller trả fragment Thymeleaf; CSRF token gửi qua header `hx-headers`.
5. **Ảnh & tiền tệ** (S): `loading="lazy"`, `width/height` cố định chống nhảy layout, ưu tiên thumbnail WebP từ 3E-4; một helper `#money` / `CurrencyFormatter` định dạng `vi-VN` (`1.250.000 ₫`) thay cho các lời gọi `#numbers.formatDecimal(...)` rải rác đang dùng dấu phân cách không thống nhất.
6. **Trạng thái & lỗi** (S): trạng thái rỗng có hành động (giỏ trống, không có kết quả tìm kiếm, chưa có đơn), loading cho thao tác HTMX, thông báo lỗi tiếng Việt cho form.
7. **Accessibility** (S): label cho mọi input, tương phản màu đạt WCAG AA, focus nhìn thấy được, điều hướng bàn phím cho menu/modal; kiểm bằng Lighthouse/axe.

**Hoàn thành khi:** không còn CDN Tailwind; mọi trang khách dùng layout chung; Lighthouse mobile ≥ 90 cho Accessibility và Best Practices ở trang chủ, chi tiết sản phẩm, checkout.

---

## Giai đoạn 5 — Hiệu năng, bảo mật & deploy

### 5.1 Hiệu năng

- Bật `hibernate.generate_statistics` ở test và viết test đếm số câu SQL cho các trang danh sách (trang chủ, danh sách sản phẩm, đơn của khách, đơn staff) để phát hiện N+1; sửa bằng `@EntityGraph` / fetch join / DTO projection.
- Index cho cột lọc/sắp xếp: `order(customer_id, created_at)`, `order(status, created_at)`, `product(created_at)`, `product(sold_count)`, `product(price)`, `cart_item(user_id)`, `favorite(user_id, product_id)` unique, `product_review(product_id, created_at)`… — xác nhận bằng `EXPLAIN` trên dữ liệu seed lớn (script sinh 10–50 nghìn sản phẩm/đơn).
- Phân trang mọi danh sách (staff orders, nhà cung cấp, tồn kho, tài khoản, giao dịch) với `PageParams` đã có.
- Cấu hình HikariCP và timeout truy vấn cho prod.

### 5.2 Bảo mật

- Security headers qua Spring Security: CSP (cần xong Giai đoạn 4 — bỏ CDN script, chuyển inline script sang file hoặc dùng nonce), HSTS (prod), `X-Content-Type-Options`, `Referrer-Policy`, `Permissions-Policy`, `frame-ancestors 'none'`.
- Cookie: `SESSION` đã HttpOnly + SameSite=Lax + Secure ở prod — kiểm lại cookie khác (remember-me nếu thêm).
- Bean Validation cho mọi form/DTO (`OrderRequest`, đăng ký, hồ sơ, sản phẩm, voucher, đánh giá…) + hiển thị lỗi theo field; bỏ bind thẳng entity `Product` trong `ProductController.updateProduct` (dùng DTO có danh sách field cho phép).
- Dọn endpoint chết (`TransactionController` trả view không tồn tại); quét phụ thuộc (OWASP Dependency-Check hoặc GitHub dependency review trong CI); rà soát upload, phân quyền mọi endpoint mới của Giai đoạn 3 bằng test MockMvc như Giai đoạn 1.

### 5.3 Test tải

- Script **k6** (`load/checkout.js`): đăng nhập → thêm giỏ → checkout, 50–200 người dùng ảo; ngưỡng p95 < 500 ms, lỗi < 1%; kiểm tra không bán vượt tồn kho sau test. Chạy với `docker compose` và ghi kết quả vào tài liệu. Theo dõi đồng thời trên Grafana (đã có từ Giai đoạn 2).

### 5.4 Deploy

- `Dockerfile` multi-stage đã có từ Giai đoạn 2; còn lại: tối ưu kích thước image (đo trước/sau), bật `spring.jpa.open-in-view=false` (đã tắt), graceful shutdown (đã bật ở prod).
- Viết `docs/DEPLOY.md` cho **một** nền tảng: đề xuất Railway (có sẵn MySQL và Redis managed) hoặc Render + MySQL ngoài (Render không cung cấp MySQL managed) + Redis managed + Cloudflare R2 cho ảnh; liệt kê biến môi trường bắt buộc, chạy migration, healthcheck, tên miền + HTTPS, backup DB.
- CI: thêm job build & push image lên GHCR khi merge `main` (chưa tự deploy nếu chưa chọn nền tảng).

**Hoàn thành khi:** không còn N+1 ở các trang danh sách (có test đếm SQL), header bảo mật đạt điểm A trên securityheaders.com ở bản deploy thử, có kết quả k6, có `DEPLOY.md` đã chạy thử được.

---

## Cần quyết định trước khi bắt đầu

1. **Tài khoản VNPay sandbox** (mã `TMN_CODE`, `HASH_SECRET`) — cần đăng ký tại cổng sandbox của VNPay; không có thì 3C chỉ test được bằng chữ ký giả lập.
2. **Tailwind (build tại chỗ) hay chuyển sang Bootstrap 5** — mục 4.1 đề xuất giữ Tailwind.
3. **Biến thể SKU (3E-6)** có nằm trong Giai đoạn 3 hay để sau — đây là thay đổi lớn nhất, chạm vào giỏ, checkout và kho.
4. **Cột thẻ cũ trong `transaction`** (`card_last4`, `card_brand`, …): xóa hẳn khi chuyển sang VNPay hay giữ cho giao dịch lịch sử.
5. **Nền tảng deploy**: Railway, Render hay VPS.
6. ~~Merge Giai đoạn 2 vào `main`~~ — đã merge (kèm phần hoàn thiện ở `docs/PHASE2_REPORT.md` mục 7).
