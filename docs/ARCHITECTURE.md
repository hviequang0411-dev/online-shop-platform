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
