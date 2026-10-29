# Online Shop Platform 🛍️

Hệ thống nền tảng mua sắm trực tuyến (Online Shopping Platform) được xây dựng bằng **Spring Boot 3**, **Thymeleaf** và **MySQL**, cung cấp giải pháp toàn diện cho cả khách hàng mua sắm và nhân viên/quản lý hệ thống.

---

## 🚀 Tính năng nổi bật

### 👤 Khách hàng (Customer)
- **Trang chủ & Danh mục sản phẩm**: Duyệt xem sản phẩm mới nhất, sản phẩm bán chạy (Top Sellers), lọc theo danh mục, tìm kiếm và phân trang.
- **Chi tiết sản phẩm & Đánh giá**: Xem chi tiết sản phẩm, hình ảnh, thông số kỹ thuật, đánh giá và nhận xét.
- **Sản phẩm yêu thích (Wishlist)**: Lưu lại các sản phẩm quan tâm.
- **Giỏ hàng & Đặt hàng**: Thêm/sửa/xóa sản phẩm trong giỏ hàng, cập nhật số lượng động, áp dụng ưu đãi.
- **Thanh toán & Đơn hàng**: Quá trình checkout rõ ràng, xem lại lịch sử đơn hàng và tình trạng giao hàng.
- **Dịch vụ khách hàng (Customer Service)**: Gửi báo cáo sự cố (đơn hàng, sản phẩm, thanh toán) và nhận phản hồi trực tiếp.
- **Quản lý tài khoản**: Đăng ký, đăng nhập, quên mật khẩu (gửi mã qua email), cập nhật thông tin cá nhân và địa chỉ nhận hàng.

### 💼 Nhân viên & Quản trị (Staff / Admin)
- **Dashboard quản trị**: Báo cáo thống kê doanh số (Sales Statistics), lượng đơn hàng và người dùng.
- **Quản lý sản phẩm & Kho hàng (Inventory)**: Thêm mới, chỉnh sửa thông tin, cập nhật số lượng tồn kho, import sản phẩm qua Excel.
- **Quản lý nhà cung cấp (Suppliers)**: Quản lý đối tác và nhà phân phối sản phẩm.
- **Xử lý đơn hàng (Order Processing)**: Xem danh sách đơn hàng, phê duyệt, chuyển trạng thái giao hàng.
- **Hỗ trợ khách hàng**: Phản hồi các yêu cầu/khiếu nại từ người dùng.

---

## 🛠️ Công nghệ sử dụng

- **Backend**: Java 17/21, Spring Boot 3.5.4
  - Spring MVC
  - Spring Data JPA (Hibernate)
  - Spring Security (Crypto / BCrypt)
  - Spring Boot Starter Mail (JavaMailSender)
  - Apache POI (Xử lý Excel)
- **Frontend**: Thymeleaf Template Engine, HTML5, CSS3, JavaScript, Bootstrap
- **Database**: MySQL 8.0+
- **Build & Dependency Management**: Apache Maven (kèm Maven Wrapper)

---

## 📋 Yêu cầu hệ thống

- **Java JDK**: 17 hoặc 21 trở lên
- **MySQL**: 8.0 trở lên
- **Git**

---

## ⚙️ Hướng dẫn cài đặt & Khởi chạy

### 1. Clone repository
```bash
git clone https://github.com/hviequang0411-dev/online-shop-platform.git
cd online-shop-platform
```

### 2. Cấu hình Cơ sở dữ liệu & Email
1. Tạo database MySQL:
   ```sql
   CREATE DATABASE smartshop CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```
2. Tạo file `src/main/resources/application.yaml` (dựa trên mẫu `application-example.yaml`):
   ```yaml
   spring:
     application:
       name: M_BL5_G1_SU25

     datasource:
       url: jdbc:mysql://localhost:3306/smartshop?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
       username: root
       password: YOUR_DB_PASSWORD   # Thay bằng mật khẩu MySQL của bạn

     jpa:
       hibernate:
         ddl-auto: update
       show-sql: true
       properties:
         hibernate:
           format_sql: true

     mail:
       host: smtp.gmail.com
       port: 587
       username: your_email@gmail.com
       password: your_app_password  # Mật khẩu ứng dụng Google (App Password)
       properties:
         mail:
           smtp:
             auth: true
             starttls:
               enable: true
               required: true
             ssl:
               trust: smtp.gmail.com

   server:
     port: 8080
   ```

### 3. Chạy ứng dụng

#### Cách 1: Sử dụng Maven Wrapper (Khuyên dùng)
- **Windows**:
  ```cmd
  mvnw.cmd spring-boot:run
  ```
  *(hoặc nhấp đúp vào file `start-app.bat`)*

- **Linux / macOS**:
  ```bash
  ./mvnw spring-boot:run
  ```

#### Cách 2: Sử dụng file jar đã đóng gói
```bash
./mvnw clean package -DskipTests
java -jar target/M_BL5_G1_SU25-0.0.1-SNAPSHOT.jar
```

---

## 🔗 Các đường dẫn chính (Endpoints)

| Chức năng | Đường dẫn |
| :--- | :--- |
| **Trang chủ** | `http://localhost:8080/guest` |
| **Đăng nhập** | `http://localhost:8080/authority/signin` |
| **Đăng ký** | `http://localhost:8080/authority/signup` |
| **Quên mật khẩu** | `http://localhost:8080/authority/forgotPassword` |
| **Giỏ hàng** | `http://localhost:8080/cart` |
| **Quản lý đơn hàng (Staff)** | `http://localhost:8080/staff/orders` |
| **Thống kê doanh số** | `http://localhost:8080/staff/sales-statistics` |

---

## 👨‍💻 Tác giả

- GitHub: [@hviequang0411-dev](https://github.com/hviequang0411-dev)
- Repository: [online-shop-platform](https://github.com/hviequang0411-dev/online-shop-platform.git)
