# Online Shop Platform 🛍️

Hệ thống nền tảng mua sắm trực tuyến (**Online Shopping Platform**) xây dựng bằng **Spring Boot 3.5.4**, **Java 17**, **Thymeleaf**, **Spring Security 6**, **Flyway** và **MySQL 8**.

Tài liệu kiến trúc chi tiết xem tại [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## 🛠️ Công nghệ sử dụng

- **Backend**: Java 17, Spring Boot 3.5.4
  - Spring MVC + Thymeleaf + `thymeleaf-extras-springsecurity6`
  - Spring Security 6 (Form Login, BCrypt cost 12, RBAC theo URL + `@PreAuthorize`, CSRF, `SessionRegistry`)
  - Spring Data JPA (Hibernate `ddl-auto: validate`) + Flyway (`db/migration/V1__...` → `V6__...`)
  - MapStruct (DTO ↔ Entity), Bucket4j (rate limiting), AWS SDK v2 S3 (`StorageService` hỗ trợ Local & S3/MinIO/R2)
  - Spring Boot Starter Mail, Apache POI (Excel)
- **Database**: MySQL 8.0+
- **Testing**: JUnit 5, Mockito, Spring Security Test, MockMvc, Testcontainers (`mysql:8.0`)

---

## 📋 Yêu cầu hệ thống

- **Java JDK**: 17+
- **MySQL**: 8.0+ (cho chạy local)
- **Docker Desktop**: đang chạy (bắt buộc để thực thi integration test với Testcontainers MySQL)

---

## ⚙️ Hướng dẫn cài đặt & Khởi chạy

### 1. Clone repository
```bash
git clone https://github.com/hviequang0411-dev/online-shop-platform.git
cd online-shop-platform
```

### 2. Cấu hình biến môi trường
`src/main/resources/application.yml` đọc cấu hình qua biến môi trường (tham khảo mẫu tại `src/main/resources/application-example.yaml`):

| Biến môi trường | Mặc định | Mô tả |
| :--- | :--- | :--- |
| `DB_URL` | `jdbc:mysql://localhost:3306/smartshop?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` | Chuỗi kết nối MySQL 8 |
| `DB_USERNAME` | `root` | Tên đăng nhập MySQL |
| `DB_PASSWORD` | *(rỗng)* | Mật khẩu MySQL |
| `MAIL_HOST` / `MAIL_PORT` | `smtp.gmail.com` / `587` | SMTP server gửi mail đặt lại mật khẩu |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | *(rỗng)* | Tài khoản SMTP (không commit secret vào Git) |
| `STORAGE_PROVIDER` | `local` | `local` (lưu đĩa cục bộ) hoặc `s3` (S3/MinIO/R2) |
| `STORAGE_LOCAL_DIR` | `data/uploads` | Thư mục lưu ảnh upload khi dùng `local` |
| `APP_BASE_URL` | `http://localhost:8080` | URL công khai của web, dùng cho link trong email (đặt lại mật khẩu) |
| `MAIL_FROM` | `no-reply@smartshop.local` | Địa chỉ người gửi email |
| `FORWARD_HEADERS_STRATEGY` | `none` | Đặt `native` khi chạy sau reverse proxy tin cậy để lấy đúng IP client (rate limit) |
| `S3_ENDPOINT`, `S3_BUCKET`, `S3_REGION`, `S3_ACCESS_KEY`, `S3_SECRET_KEY` | *(rỗng)* | Cấu hình khi `STORAGE_PROVIDER=s3` |

### 3. Migration & Nạp dữ liệu mẫu (Seed Data)
Khi ứng dụng khởi động, **Flyway** tự động chạy toàn bộ migration từ `src/main/resources/db/migration/V1__baseline.sql` đến `V6__add_login_lockout_fields.sql`.

Sau lần khởi động đầu tiên (hoặc sau khi Flyway tạo bảng xong), nạp dữ liệu mẫu idempotent bằng:
```bash
mysql -u root -p smartshop < scripts/seed_sample_data.sql
```

Tài khoản mẫu trong `scripts/seed_sample_data.sql` (mật khẩu chung: `Admin@123`):
- **Admin**: `admin`
- **Staff**: `staff`
- **Customer**: `customer`

### 4. Chạy ứng dụng
- **Linux / macOS**:
  ```bash
  ./mvnw spring-boot:run
  ```
- **Windows**:
  ```cmd
  .\mvnw.cmd spring-boot:run
  ```

---

## 🧪 Kiểm thử (Unit & Integration Tests)

Đảm bảo **Docker Desktop** đang chạy (để Testcontainers khởi tạo container `mysql:8.0`), sau đó chạy:

- **Linux / macOS**:
  ```bash
  ./mvnw verify
  ```
- **Windows**:
  ```cmd
  .\mvnw.cmd verify
  ```

---

## 🔗 Các đường dẫn chính (Endpoints)

| Chức năng | Đường dẫn | Quyền truy cập |
| :--- | :--- | :--- |
| **Trang chủ** | `http://localhost:8080/guest` | Công khai |
| **Đăng nhập / Đăng ký** | `http://localhost:8080/authority/signin`, `/authority/signup` | Công khai |
| **Quên mật khẩu** | `http://localhost:8080/authority/forgot-password` | Công khai (có rate limit) |
| **Giỏ hàng & Checkout** | `http://localhost:8080/cart/cart-list`, `/checkout` | Đã đăng nhập |
| **Đơn hàng của tôi** | `http://localhost:8080/order/order-list` | Đã đăng nhập |
| **Quản lý đơn hàng / Kho / NCC** | `http://localhost:8080/staff/orders`, `/inventory`, `/suppliers`, `/product` | `STAFF`, `ADMIN` |
| **Quản lý tài khoản** | `http://localhost:8080/account-list` | `ADMIN` |

---

## 👨‍💻 Tác giả

- GitHub: [@hviequang0411-dev](https://github.com/hviequang0411-dev)
- Repository: [online-shop-platform](https://github.com/hviequang0411-dev/online-shop-platform.git)
