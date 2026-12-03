-- Sample seed data for Online Shop Platform (MySQL 8, idempotent)
-- Default password for all sample accounts below: Admin@123 (BCrypt cost 12)

INSERT INTO provinces (province_code, name) VALUES
    ('01', 'Thành phố Hà Nội'),
    ('79', 'Thành phố Hồ Chí Minh'),
    ('48', 'Thành phố Đà Nẵng')
ON DUPLICATE KEY UPDATE name = VALUES(name);

INSERT INTO ward (ward_code, name, province_code) VALUES
    ('00001', 'Phường Phúc Xá', '01'),
    ('00004', 'Phường Trúc Bạch', '01'),
    ('26734', 'Phường Bến Nghé', '79'),
    ('20194', 'Phường Thạch Thang', '48')
ON DUPLICATE KEY UPDATE name = VALUES(name), province_code = VALUES(province_code);

INSERT INTO category (category_id, name) VALUES
    (1, 'Điện tử'),
    (2, 'Thời trang'),
    (3, 'Gia dụng'),
    (4, 'Thực phẩm')
ON DUPLICATE KEY UPDATE name = VALUES(name);

INSERT INTO supplier (supplier_id, name, email, phone, address, region, product_type, status, notes, created_at, updated_at) VALUES
    (1, 'Công ty TNHH Phân Phối Aura', 'contact@auradist.vn', '0281234567', 'Quận 1, TP. Hồ Chí Minh', 'TP. Hồ Chí Minh', 'Đồ gia dụng', 'ACTIVE', 'Nhà cung cấp mẫu', NOW(6), NOW(6))
ON DUPLICATE KEY UPDATE name = VALUES(name), status = VALUES(status);

INSERT INTO product (product_id, name, description, instruc, feature, expiry, origin, price, supplier_id, quantity, min_quantity, status, image_url, created_at, updated_at, import_price, sale_price, brand, rating, discount, sku, review_count, sold_count) VALUES
    (1, 'Tai nghe Sony WH-1000XM5', 'Tai nghe chống ồn chủ động cao cấp', 'Sạc qua cổng USB-C', 'Chống ồn AI, pin 30 giờ', NULL, 'Nhật Bản', 7990000.00, 1, 25, 5, 'IN_STOCK', '/uploads/sony_wh1000xm5.jpg', NOW(6), NOW(6), 6200000.00, 7990000.00, 'Sony', 4.9, 0, 'SKU-SONY-XM5', 12, 18),
    (2, 'Nồi chiên không dầu Philips', 'Nồi chiên dung tích 6.2L công nghệ Rapid Air', 'Vệ sinh khay sau khi nguội', 'Màn hình cảm ứng', NULL, 'Hà Lan', 3490000.00, 1, 15, 3, 'IN_STOCK', '/uploads/philips_airfryer.jpg', NOW(6), NOW(6), 2700000.00, 3490000.00, 'Philips', 4.7, 0, 'SKU-PHI-AF01', 8, 10),
    (3, 'Gạo ST25 Túi 5kg', 'Gạo thơm đặc sản Sóc Trăng', 'Vo nhẹ trước khi nấu', 'Hạt dài dẻo thơm', '12 tháng', 'Việt Nam', 185000.00, 1, 100, 10, 'IN_STOCK', '/uploads/st25_rice.jpg', NOW(6), NOW(6), 140000.00, 185000.00, 'ST25', 4.8, 0, 'SKU-ST25-5KG', 30, 45)
ON DUPLICATE KEY UPDATE name = VALUES(name);

INSERT IGNORE INTO product_category (product_id, category_id) VALUES
    (1, 1),
    (2, 3),
    (3, 4);

INSERT INTO users (user_id, username, email, password, created_at, updated_at, is_deleted, role, status, phone_number, birthday, address1, address2) VALUES
    (1, 'admin', 'admin@aurashop.vn', '$2a$12$uWVXJtWlbgYF1l8UwtSIh.UslPLjGUzBdn8wMFy2cjCZko5JIieca', NOW(6), NOW(6), b'0', 'ADMIN', 'ACTIVE', '0900000001', '1990-01-01', 'Hà Nội', NULL),
    (2, 'staff', 'staff@aurashop.vn', '$2a$12$uWVXJtWlbgYF1l8UwtSIh.UslPLjGUzBdn8wMFy2cjCZko5JIieca', NOW(6), NOW(6), b'0', 'STAFF', 'ACTIVE', '0900000002', '1995-05-05', 'Hà Nội', NULL),
    (3, 'customer', 'customer@aurashop.vn', '$2a$12$uWVXJtWlbgYF1l8UwtSIh.UslPLjGUzBdn8wMFy2cjCZko5JIieca', NOW(6), NOW(6), b'0', 'CUSTOMER', 'ACTIVE', '0900000003', '2000-10-10', 'TP. Hồ Chí Minh', NULL)
ON DUPLICATE KEY UPDATE email = VALUES(email);

INSERT INTO staff (staff_id, firstname, lastname) VALUES
    (2, 'Nhân Viên', 'Vận Hành')
ON DUPLICATE KEY UPDATE firstname = VALUES(firstname), lastname = VALUES(lastname);

INSERT INTO customer (customer_id, firstname, lastname) VALUES
    (3, 'Khách Hàng', 'Mẫu')
ON DUPLICATE KEY UPDATE firstname = VALUES(firstname), lastname = VALUES(lastname);
