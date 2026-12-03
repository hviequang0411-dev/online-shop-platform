# Prompt: Sửa lỗi & nâng cấp Online Shop Platform

> Dán toàn bộ nội dung dưới đường kẻ vào Claude Code (hoặc AI coding agent khác) ở thư mục gốc dự án.
> Nên chạy **từng giai đoạn một** (ví dụ: "Thực hiện Giai đoạn 1 trong docs/UPGRADE_PROMPT.md"), review và commit sau mỗi giai đoạn.

---

## Vai trò

Bạn là senior Java/Spring engineer từng làm ở các sàn thương mại điện tử lớn (Shopee, Tiki, Lazada, Amazon). Nhiệm vụ: đưa dự án `online-shop-platform` (Spring Boot 3.5, Java 17, Thymeleaf, Spring Data JPA, MySQL 8, Maven) từ mức đồ án lên mức **có thể vận hành thật**, áp dụng các thực hành và tech stack mà các sàn lớn dùng — **nhưng ở quy mô phù hợp** với một dự án một người/nhóm nhỏ.

## Nguyên tắc bắt buộc

1. **Modular monolith, không microservices.** Các sàn lớn tách microservices vì có hàng trăm team; dự án này giữ một ứng dụng Spring Boot, nhưng chia module rõ ràng (`catalog`, `cart`, `order`, `payment`, `user`, `customerservice`, `admin`) với ranh giới service rõ, để sau này có thể tách nếu cần.
2. **Chỉ thêm công nghệ khi giải quyết vấn đề cụ thể.** Mỗi công nghệ mới phải ghi rõ trong `docs/ARCHITECTURE.md`: dùng để làm gì, sàn lớn nào dùng tương tự, có thể tắt/thay thế ra sao.
3. **Giữ ứng dụng chạy được sau mỗi giai đoạn.** `./mvnw verify` phải pass; `docker compose up` phải khởi động được toàn bộ.
4. **Không phá dữ liệu hiện có.** Dùng Flyway migration; cung cấp script seed dữ liệu mẫu.
5. **Không lưu dữ liệu nhạy cảm.** Không lưu CVV, không lưu số thẻ đầy đủ, không commit secret.
6. Code, tên biến tiếng Anh; thông báo giao diện tiếng Việt; commit nhỏ, mô tả rõ.
7. Trước khi sửa mỗi giai đoạn, đọc code liên quan và liệt kê kế hoạch; sau khi xong, tóm tắt thay đổi và cách kiểm tra.

---

## Giai đoạn 1 — Sửa lỗi nghiêm trọng (bắt buộc làm trước)

Các lỗi đã được xác nhận trong code hiện tại:

| # | Lỗi | Vị trí | Yêu cầu sửa |
|---|-----|--------|-------------|
| 1 | Không có phân quyền: mọi trang admin/staff (`/account-list`, `/account-edit/{id}`, `/staff/orders`, `/product/update`, `/suppliers/**`, `/inventory/**`, `/transactions/**`, `/api/products/**`) truy cập được khi chưa đăng nhập; ai cũng có thể tự nâng quyền lên STAFF qua `POST /account-edit/{id}` | `UserScreen/controller/UserController.java` và các controller trên | Tích hợp **Spring Security đầy đủ** (`spring-boot-starter-security`): form login dùng `UserDetailsService` trên bảng `Users`, BCrypt hiện có, phân quyền theo URL + `@PreAuthorize`, vai trò `CUSTOMER`/`STAFF`/`ADMIN`. Chỉ ADMIN được đổi role. Bỏ `session.getAttribute("loggedInUser")` rải rác, thay bằng `@AuthenticationPrincipal`. |
| 2 | Checkout dùng giỏ hàng của user id `1` | `OrderScreen/service/OrderServiceImpl.java:87` | Dùng user đang đăng nhập. |
| 3 | `checkout()` bắt mọi exception rồi trả `null` trong `@Transactional` → không rollback, tồn kho bị trừ dở, đơn `total = 0` | `OrderServiceImpl.checkout` | Ném exception nghiệp vụ (`OutOfStockException`…), để transaction rollback; controller xử lý và hiển thị lỗi. Dùng optimistic locking (`@Version`) hoặc `UPDATE ... WHERE quantity >= ?` để chống bán vượt tồn kho khi đặt đồng thời. |
| 4 | IDOR: xem/đổi trạng thái đơn của người khác | `OrderHistoryController` (`/order/order-list/{id}`, `POST /order/{id}/status`), `PaymentController` | Kiểm tra quyền sở hữu đơn; khách chỉ được **hủy** đơn của mình khi còn `PENDING`; chuyển trạng thái khác chỉ STAFF làm, theo state machine hợp lệ. Thêm quan hệ `Order.customer` trực tiếp nếu cần. |
| 5 | Lưu CVV và số thẻ đầy đủ | `PaymentScreen/entity/Transaction.java` | Xóa cột CVV (migration), chỉ lưu `cardLast4`, `cardBrand`. |
| 6 | Thuế tính không nhất quán (trang payment `total × 1.08`, trang summary `total / 1.08`); tiền dùng `Double` | `PaymentController`, `OrderHistoryController`, `Order.total` | Lưu snapshot trên đơn: `subtotal`, `discount`, `shippingFee`, `tax`, `grandTotal` (đều `BigDecimal`, `NUMERIC(15,2)`); tính một lần tại checkout trong một `PricingService`. `OrderDetail` lưu `unitPrice` và `lineTotal`. |
| 7 | Không có CSRF; xóa supplier bằng GET | toàn bộ form, `SupplierController` | Bật CSRF của Spring Security, thêm token vào form Thymeleaf; mọi thao tác thay đổi dữ liệu dùng POST/PUT/DELETE. |
| 8 | Quên mật khẩu tiết lộ email có tồn tại; không giới hạn đăng nhập sai | `AuthorizedServiceImpl`, `AuthorizedController` | Luôn trả cùng một thông báo; rate limit (Bucket4j) cho login/forgot-password; khóa tạm sau N lần sai. |
| 9 | Ảnh upload ghi vào `src/main/resources/static/uploads` | `WebConfig`, `ProductController` | Tạo interface `StorageService` với 2 implementation: local disk (thư mục cấu hình qua `app.storage.path`) và S3-compatible (MinIO local / AWS S3 / Cloudflare R2). Kiểm tra loại file và kích thước. |
| 10 | Session lưu nguyên entity `User` → khóa tài khoản/đổi quyền không có hiệu lực ngay | toàn dự án | Spring Security nạp lại user; khi admin khóa tài khoản thì vô hiệu session của user đó. |

**Dọn dẹp kèm theo:**
- `pom.xml`: bỏ dependency trùng (`data-jpa`, `mail`, `modelmapper`), bỏ `mssql-jdbc`, đổi sang `com.mysql:mysql-connector-j`, chọn **một** mapper (giữ MapStruct, bỏ ModelMapper).
- Gộp repository trùng (`PaymentRepository`/`PaymentRepository2`; `UserRepos`/`UserRepositoryCart`/`UserRepository`), gộp `dto/reponse` vào `dto/response`, đổi `Cart_Items` → `CartItem`.
- Controller không gọi repository trực tiếp; logic nghiệp vụ nằm ở service.
- Thêm `@ControllerAdvice` xử lý lỗi tập trung + trang lỗi 403/404/500 tiếng Việt.
- `ddl-auto: validate` + **Flyway** (`db/migration/V1__baseline.sql` từ schema hiện tại, `V2__...` cho các thay đổi).

**Test giai đoạn 1** (JUnit 5 + Mockito + **Testcontainers MySQL**):
- Người chưa đăng nhập / CUSTOMER bị chặn khỏi các URL staff/admin (MockMvc).
- CUSTOMER không xem được đơn của người khác.
- Checkout dùng đúng giỏ hàng; hết hàng thì rollback toàn bộ; 2 request đồng thời không bán vượt tồn kho.
- Tổng tiền đơn = tổng tiền hiển thị ở mọi trang.

---

## Giai đoạn 2 — Nền tảng hạ tầng (theo cách các sàn lớn làm)

| Công nghệ | Dùng để | Tham khảo |
|-----------|---------|-----------|
| **Docker + Docker Compose** | Chạy app + MySQL + Redis + MinIO + Mailpit bằng một lệnh | Chuẩn chung của mọi sàn |
| **Redis** | Lưu session (Spring Session) để scale nhiều instance; cache danh mục, sản phẩm hot, trang chủ (`@Cacheable`); giỏ hàng của khách chưa đăng nhập; rate limit | Shopee, Tiki, Amazon (ElastiCache) |
| **Flyway** | Quản lý schema có version | Tiêu chuẩn ngành |
| **Spring Boot Actuator + Micrometer + Prometheus + Grafana** | Health check, metrics (số đơn, thời gian checkout, lỗi thanh toán) | Observability stack phổ biến |
| **Logging JSON có correlation id** (Logback + MDC) | Truy vết request | Tiêu chuẩn ngành |
| **GitHub Actions CI** | Build, test (Testcontainers), kiểm tra format (Spotless), quét dependency (OWASP / Dependabot) mỗi PR | Tiêu chuẩn ngành |
| **Cấu hình theo profile** (`dev`, `test`, `prod`) + biến môi trường | Không hardcode secret | 12-factor app |

Kết quả: `docker compose up` → mở `http://localhost:8080` dùng được ngay với dữ liệu seed; `README.md` cập nhật hướng dẫn.

---

## Giai đoạn 3 — Nâng cấp tính năng (tham khảo Shopee / Tiki / Lazada / Amazon)

Làm theo thứ tự ưu tiên; mỗi tính năng có migration, test và giao diện.

### 3.1 Danh mục & tìm kiếm
- **Biến thể sản phẩm (SKU):** sản phẩm có nhiều biến thể (màu, size), mỗi SKU có giá, tồn kho, ảnh riêng — như Shopee/Tiki.
- **Nhiều ảnh / gallery** cho mỗi sản phẩm, thumbnail tự resize.
- **Danh mục nhiều cấp** (cây danh mục) + breadcrumb.
- **Tìm kiếm:** bắt đầu bằng MySQL FULLTEXT; thiết kế interface `ProductSearchService` để có thể thay bằng **Elasticsearch/OpenSearch** (Shopee, Tiki, Amazon dùng) — gợi ý từ khóa (autocomplete), bỏ dấu tiếng Việt, lọc theo giá/danh mục/đánh giá/thương hiệu, sắp xếp (mới nhất, bán chạy, giá).
- **SEO:** URL thân thiện (`/p/{slug}-{id}`), meta tags, Open Graph, `sitemap.xml`.

### 3.2 Đánh giá & tương tác
- **Đánh giá sản phẩm** (1–5 sao, nội dung, ảnh) — chỉ người đã mua và đơn đã giao mới được đánh giá (template `product/rating.html` đã có, cần hoàn thiện backend).
- Điểm trung bình, phân bố sao, lọc đánh giá có ảnh.
- **Sản phẩm đã xem gần đây**, **sản phẩm tương tự** (cùng danh mục/khoảng giá).

### 3.3 Giỏ hàng & checkout
- Giỏ hàng cho khách chưa đăng nhập (Redis/cookie), **gộp vào giỏ** khi đăng nhập.
- Chọn từng sản phẩm trong giỏ để thanh toán (như Shopee).
- **Sổ địa chỉ** nhiều địa chỉ, địa chỉ mặc định (dùng bảng Province/Ward hiện có).
- **Voucher/mã giảm giá** (entity `Voucher` đã có): giảm theo % hoặc số tiền, đơn tối thiểu, giới hạn lượt dùng/người, hạn sử dụng, voucher miễn phí vận chuyển.
- **Phí vận chuyển:** interface `ShippingFeeCalculator`; implementation mặc định theo tỉnh/trọng lượng; có thể tích hợp API **GHN / GHTK** (sandbox).
- **Idempotency key** cho submit đơn để chống double-click tạo 2 đơn.

### 3.4 Thanh toán
- Tích hợp cổng thanh toán Việt Nam ở **chế độ sandbox**: **VNPay** (ưu tiên), **MoMo**; giữ COD.
- Xử lý callback/IPN có kiểm tra chữ ký, idempotent; trạng thái thanh toán tách khỏi trạng thái đơn.
- Không bao giờ nhận/lưu thông tin thẻ trên server mình — để cổng thanh toán xử lý.
- Tự hủy đơn chưa thanh toán sau 30 phút (`@Scheduled`), hoàn lại tồn kho.

### 3.5 Đơn hàng & vận hành
- **State machine đơn hàng:** `PENDING → CONFIRMED → SHIPPING → DELIVERED → COMPLETED`, nhánh `CANCELLED`, `RETURN_REQUESTED → RETURNED/REFUNDED`; lưu lịch sử trạng thái (ai đổi, lúc nào).
- **Timeline theo dõi đơn** cho khách (như Shopee).
- **Domain events** (`OrderPlacedEvent`, `OrderStatusChangedEvent`, `PaymentSucceededEvent`) qua `ApplicationEventPublisher` + `@TransactionalEventListener` + `@Async`, dùng **outbox pattern** để có thể thay bằng Kafka/RabbitMQ sau này (Shopee/Tiki dùng Kafka).
- **Email thông báo** (xác nhận đơn, thay đổi trạng thái, đặt lại mật khẩu) bằng template Thymeleaf, gửi bất đồng bộ.
- Xác thực email khi đăng ký.

### 3.6 Trang quản trị
- Dashboard: doanh thu theo ngày/tuần/tháng, top sản phẩm, tỉ lệ hủy, đơn chờ xử lý, cảnh báo sắp hết hàng (biểu đồ bằng Chart.js).
- Quản lý voucher, đánh giá (ẩn đánh giá vi phạm), banner trang chủ / flash sale.
- **Audit log** thao tác admin (ai sửa gì, lúc nào).
- Xuất báo cáo Excel (đã có Apache POI).

### 3.7 (Tùy chọn, làm sau cùng) Flash sale
- Giá khuyến mãi theo khung giờ, giới hạn số lượng; trừ tồn kho bằng Redis atomic (`DECR`/Lua) rồi đồng bộ DB — cách Shopee xử lý tải cao.

---

## Giai đoạn 4 — Giao diện & trải nghiệm

- Thống nhất design system: một file `theme.css` với biến màu, khoảng cách, font; Bootstrap 5 nhất quán trên mọi trang; tách layout chung bằng Thymeleaf Layout Dialect (header/footer/breadcrumb đã có trong `component/`).
- **Responsive mobile-first** (phần lớn khách sàn TMĐT VN mua trên điện thoại).
- Tương tác không reload trang (thêm vào giỏ, cập nhật số lượng, yêu thích) bằng **HTMX** hoặc fetch API — giữ Thymeleaf, không chuyển sang SPA.
- Lazy-load ảnh, WebP, định dạng tiền `₫` theo locale `vi-VN`.
- Trạng thái rỗng, loading, thông báo lỗi rõ ràng; kiểm tra accessibility (label, contrast, điều hướng bàn phím).

---

## Giai đoạn 5 — Hiệu năng, bảo mật & deploy

- Sửa N+1 query (`@EntityGraph`, fetch join), thêm index cho cột lọc/sắp xếp, phân trang mọi danh sách.
- Security headers (CSP, HSTS), cookie `HttpOnly`/`Secure`/`SameSite`, validate mọi input bằng Bean Validation.
- Test tải cơ bản cho checkout bằng **k6** hoặc Gatling.
- Dockerfile multi-stage, image nhỏ; hướng dẫn deploy lên một nền tảng (Render / Railway / VPS) với MySQL managed + Redis managed + S3/R2 cho ảnh.

---

## Định nghĩa hoàn thành (mỗi giai đoạn)

- [ ] `./mvnw verify` pass, có test cho phần thay đổi
- [ ] `docker compose up` chạy được với dữ liệu seed
- [ ] Không còn lỗi nào trong bảng Giai đoạn 1 (kiểm lại bằng test)
- [ ] `README.md` và `docs/ARCHITECTURE.md` được cập nhật
- [ ] Tóm tắt: đã làm gì, cách kiểm tra thủ công, việc còn lại
