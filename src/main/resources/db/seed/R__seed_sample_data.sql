-- Sample data for local development and docker compose (MySQL 8).
-- Flyway repeatable migration, only on the locations of the dev profile / FLYWAY_LOCATIONS in compose;
-- never part of the prod migration path. Every statement is INSERT IGNORE: rows that already exist
-- (same primary or unique key) are left untouched, so re-running it never overwrites real data.
-- Product images are bundled in the jar (classpath:/static/uploads) and served under /uploads/.
-- Default password for all sample accounts below: Admin@123 (BCrypt cost 12)

INSERT IGNORE INTO provinces (province_code, name) VALUES
    ('01', 'Thành phố Hà Nội'),
    ('79', 'Thành phố Hồ Chí Minh'),
    ('48', 'Thành phố Đà Nẵng');

INSERT IGNORE INTO ward (ward_code, name, province_code) VALUES
    ('00001', 'Phường Phúc Xá', '01'),
    ('00004', 'Phường Trúc Bạch', '01'),
    ('26734', 'Phường Bến Nghé', '79'),
    ('20194', 'Phường Thạch Thang', '48');

INSERT IGNORE INTO category (category_id, name, parent_id, slug) VALUES
    (1, 'Điện tử', NULL, 'dien-tu'),
    (2, 'Thời trang', NULL, 'thoi-trang'),
    (3, 'Gia dụng', NULL, 'gia-dung'),
    (4, 'Thực phẩm', NULL, 'thuc-pham'),
    (5, 'Làm đẹp', NULL, 'lam-dep'),
    (6, 'Âm thanh & Phụ kiện', 1, 'am-thanh-phu-kien'),
    (7, 'Thiết bị thông minh', 1, 'thiet-bi-thong-minh');

INSERT IGNORE INTO supplier (supplier_id, name, email, phone, address, region, product_type, status, notes, created_at, updated_at) VALUES
    (1, 'Công ty TNHH Phân Phối Aura', 'contact@auradist.vn', '0281234567', 'Quận 1, TP. Hồ Chí Minh', 'TP. Hồ Chí Minh', 'Đồ gia dụng', 'ACTIVE', 'Nhà cung cấp mẫu', NOW(6), NOW(6));

INSERT IGNORE INTO product (product_id, name, description, instruc, feature, expiry, origin, price, supplier_id, quantity, min_quantity, status, image_url, created_at, updated_at, import_price, sale_price, brand, rating, discount, sku, review_count, sold_count) VALUES
    (1, 'Tai nghe Sony WH-1000XM5', 'Tai nghe chống ồn chủ động cao cấp', 'Sạc qua cổng USB-C', 'Chống ồn AI, pin 30 giờ', NULL, 'Nhật Bản', 7990000.00, 1, 25, 5, 'IN_STOCK', '/uploads/sony_wh1000xm5.jpg', NOW(6) - INTERVAL 29 DAY, NOW(6) - INTERVAL 29 DAY, 5752800.00, 7990000.00, 'Sony', 4.9, 0, 'SKU-SONY-XM5', 12, 18),
    (2, 'Nồi chiên không dầu Philips', 'Nồi chiên dung tích 6.2L công nghệ Rapid Air', 'Vệ sinh khay sau khi nguội', 'Màn hình cảm ứng', NULL, 'Hà Lan', 3490000.00, 1, 15, 3, 'IN_STOCK', '/uploads/philips_airfryer.jpg', NOW(6) - INTERVAL 28 DAY, NOW(6) - INTERVAL 28 DAY, 2512800.00, 3490000.00, 'Philips', 4.7, 0, 'SKU-PHI-AF01', 8, 10),
    (3, 'Gạo ST25 Túi 5kg', 'Gạo thơm đặc sản Sóc Trăng', 'Vo nhẹ trước khi nấu', 'Hạt dài dẻo thơm', '12 tháng', 'Việt Nam', 185000.00, 1, 100, 10, 'IN_STOCK', '/uploads/st25_rice.jpg', NOW(6) - INTERVAL 27 DAY, NOW(6) - INTERVAL 27 DAY, 133200.00, 185000.00, 'ST25', 4.8, 0, 'SKU-ST25-5KG', 30, 45),
    (4, 'Áo thun Adidas Essentials', 'Áo thun cotton thoáng khí, form regular', 'Giặt máy ở 30°C, không dùng chất tẩy', 'Vải cotton co giãn, logo in bền màu', NULL, 'Việt Nam', 650000.00, 1, 60, 10, 'IN_STOCK', '/uploads/adidas_tshirt.jpg', NOW(6) - INTERVAL 26 DAY, NOW(6) - INTERVAL 26 DAY, 468000.00, 585000.00, 'Adidas', 4.6, 10, 'SKU-ADI-TEE01', 41, 120),
    (5, 'Apple Watch Series 8 GPS 41mm', 'Đồng hồ thông minh theo dõi sức khỏe và luyện tập', 'Sạc bằng đế sạc từ tính', 'Đo nhịp tim, SpO2, phát hiện va chạm', NULL, 'Mỹ', 9990000.00, 1, 12, 3, 'IN_STOCK', '/uploads/apple_watch8.jpg', NOW(6) - INTERVAL 25 DAY, NOW(6) - INTERVAL 25 DAY, 7192800.00, 9490500.00, 'Apple', 4.8, 5, 'SKU-APL-W8-41', 27, 33),
    (6, 'Nước tẩy trang Bioderma Sensibio H2O 500ml', 'Nước tẩy trang dịu nhẹ cho da nhạy cảm', 'Thấm bông tẩy trang, lau nhẹ không cần rửa lại', 'Công nghệ micellar, không cồn', '36 tháng', 'Pháp', 495000.00, 1, 80, 10, 'IN_STOCK', '/uploads/bioderma_cleanser.jpg', NOW(6) - INTERVAL 24 DAY, NOW(6) - INTERVAL 24 DAY, 356400.00, 495000.00, 'Bioderma', 4.9, 0, 'SKU-BIO-H2O500', 95, 310),
    (7, 'Trà xanh C2 hương chanh (lốc 6 chai 455ml)', 'Trà xanh giải nhiệt vị chanh tự nhiên', 'Ngon hơn khi uống lạnh', 'Chiết xuất trà xanh tự nhiên', '9 tháng', 'Việt Nam', 54000.00, 1, 200, 20, 'IN_STOCK', '/uploads/c2_greentea.jpg', NOW(6) - INTERVAL 23 DAY, NOW(6) - INTERVAL 23 DAY, 38880.00, 54000.00, 'C2', 4.5, 0, 'SKU-C2-LEMON6', 22, 260),
    (8, 'Kem dưỡng ẩm Cetaphil 453g', 'Kem dưỡng ẩm cho da khô và nhạy cảm', 'Thoa đều lên da sạch 2 lần mỗi ngày', 'Không hương liệu, không gây bít lỗ chân lông', '36 tháng', 'Canada', 445000.00, 1, 70, 10, 'IN_STOCK', '/uploads/cetaphil_moisturizer.jpg', NOW(6) - INTERVAL 22 DAY, NOW(6) - INTERVAL 22 DAY, 320400.00, 445000.00, 'Cetaphil', 4.8, 0, 'SKU-CET-MC453', 64, 180),
    (9, 'Laptop Dell XPS 13 9315', 'Laptop mỏng nhẹ cao cấp màn hình 13.4 inch', 'Sạc bằng adapter USB-C đi kèm', 'Intel Core i7, RAM 16GB, SSD 512GB', NULL, 'Mỹ', 32990000.00, 1, 8, 2, 'IN_STOCK', '/uploads/dell_xps13.jpg', NOW(6) - INTERVAL 21 DAY, NOW(6) - INTERVAL 21 DAY, 23752800.00, 30350800.00, 'Dell', 4.7, 8, 'SKU-DELL-XPS13', 15, 9),
    (10, 'Máy hút bụi Dyson V11 Absolute', 'Máy hút bụi không dây lực hút mạnh', 'Sạc đầy trước lần dùng đầu tiên', 'Cảm biến bụi, pin 60 phút', NULL, 'Malaysia', 15990000.00, 1, 10, 2, 'IN_STOCK', '/uploads/dyson_v11.jpg', NOW(6) - INTERVAL 20 DAY, NOW(6) - INTERVAL 20 DAY, 11512800.00, 15990000.00, 'Dyson', 4.8, 0, 'SKU-DYS-V11ABS', 19, 14),
    (11, 'Túi xách Gucci GG Marmont', 'Túi đeo vai da thật khóa GG kim loại', 'Bảo quản trong túi vải đi kèm', 'Da matelassé, dây xích có thể điều chỉnh', NULL, 'Ý', 52000000.00, 1, 3, 1, 'IN_STOCK', '/uploads/gucci_bag.jpg', NOW(6) - INTERVAL 19 DAY, NOW(6) - INTERVAL 19 DAY, 37440000.00, 52000000.00, 'Gucci', 4.9, 0, 'SKU-GUC-MARMONT', 6, 2),
    (12, 'Mì Hảo Hảo tôm chua cay (thùng 30 gói)', 'Mì ăn liền hương vị tôm chua cay quen thuộc', 'Nấu với 400ml nước sôi trong 3 phút', 'Gói gia vị đậm đà', '6 tháng', 'Việt Nam', 125000.00, 1, 150, 20, 'IN_STOCK', '/uploads/haohao_noodle.jpg', NOW(6) - INTERVAL 18 DAY, NOW(6) - INTERVAL 18 DAY, 90000.00, 125000.00, 'Acecook', 4.6, 0, 'SKU-HH-30PK', 88, 540),
    (13, 'Mặt nạ Innisfree My Real Squeeze (hộp 10 miếng)', 'Mặt nạ giấy chiết xuất thiên nhiên cấp ẩm', 'Đắp 15-20 phút sau bước toner', 'Nhiều loại chiết xuất, giấy mềm mịn', '24 tháng', 'Hàn Quốc', 220000.00, 1, 90, 10, 'IN_STOCK', '/uploads/innisfree_mask.jpg', NOW(6) - INTERVAL 17 DAY, NOW(6) - INTERVAL 17 DAY, 158400.00, 220000.00, 'Innisfree', 4.5, 0, 'SKU-INN-MASK10', 37, 150),
    (14, 'Loa Bluetooth JBL Flip 5', 'Loa di động chống nước IPX7 âm bass mạnh', 'Sạc qua cổng USB-C', 'Pin 12 giờ, kết nối PartyBoost', NULL, 'Mỹ', 2190000.00, 1, 30, 5, 'IN_STOCK', '/uploads/jbl_flip5.jpg', NOW(6) - INTERVAL 16 DAY, NOW(6) - INTERVAL 16 DAY, 1576800.00, 1861500.00, 'JBL', 4.7, 15, 'SKU-JBL-FLIP5', 52, 76),
    (15, 'Kem chống nắng La Roche-Posay Anthelios 50ml', 'Kem chống nắng phổ rộng SPF50+ cho da nhạy cảm', 'Thoa 15 phút trước khi ra nắng, thoa lại sau 2 giờ', 'Kết cấu mỏng nhẹ, không nhờn rít', '36 tháng', 'Pháp', 520000.00, 1, 85, 10, 'IN_STOCK', '/uploads/laroche_sunscreen.jpg', NOW(6) - INTERVAL 15 DAY, NOW(6) - INTERVAL 15 DAY, 374400.00, 520000.00, 'La Roche-Posay', 4.9, 0, 'SKU-LRP-ANT50', 120, 400),
    (16, 'Quần jean Levi''s 501 Original', 'Quần jean ống đứng kinh điển', 'Giặt mặt trái, không sấy nóng', 'Denim 100% cotton, cúc kim loại', NULL, 'Mỹ', 1890000.00, 1, 40, 5, 'IN_STOCK', '/uploads/levis_501.jpg', NOW(6) - INTERVAL 14 DAY, NOW(6) - INTERVAL 14 DAY, 1360800.00, 1890000.00, 'Levi''s', 4.6, 0, 'SKU-LEV-501', 29, 58),
    (17, 'Smart TV LG OLED 55 inch C3', 'Tivi OLED 4K 55 inch cho màu đen tuyệt đối', 'Lắp đặt bởi kỹ thuật viên hãng', 'Bộ xử lý α9 Gen6, webOS, 120Hz', NULL, 'Hàn Quốc', 32900000.00, 1, 5, 1, 'IN_STOCK', '/uploads/lg_oled55.jpg', NOW(6) - INTERVAL 13 DAY, NOW(6) - INTERVAL 13 DAY, 23688000.00, 32900000.00, 'LG', 4.8, 0, 'SKU-LG-OLED55C3', 11, 6),
    (18, 'Máy giặt LG Inverter 9kg', 'Máy giặt cửa trước tiết kiệm điện', 'Vệ sinh lồng giặt mỗi tháng', 'Công nghệ AI DD, giặt hơi nước', NULL, 'Việt Nam', 8490000.00, 1, 9, 2, 'IN_STOCK', '/uploads/lg_washer.jpg', NOW(6) - INTERVAL 12 DAY, NOW(6) - INTERVAL 12 DAY, 6112800.00, 8490000.00, 'LG', 4.6, 0, 'SKU-LG-WASH9', 17, 21),
    (19, 'Son MAC Ruby Woo', 'Son thỏi đỏ lì huyền thoại', 'Thoa trực tiếp hoặc dùng cọ môi', 'Chất son lì, lên màu chuẩn', '36 tháng', 'Mỹ', 590000.00, 1, 3, 5, 'IN_STOCK', '/uploads/mac_rubywoo.jpg', NOW(6) - INTERVAL 11 DAY, NOW(6) - INTERVAL 11 DAY, 424800.00, 590000.00, 'MAC', 4.8, 0, 'SKU-MAC-RUBYWOO', 73, 205),
    (20, 'Cà phê Nescafé 3in1 (hộp 20 gói)', 'Cà phê hòa tan đậm đà', 'Pha với 70ml nước nóng', 'Hương vị cân bằng, tiện lợi', '18 tháng', 'Việt Nam', 68000.00, 1, 180, 20, 'IN_STOCK', '/uploads/nescafe_coffee.jpg', NOW(6) - INTERVAL 10 DAY, NOW(6) - INTERVAL 10 DAY, 48960.00, 68000.00, 'Nescafé', 4.4, 0, 'SKU-NES-3IN1', 45, 330),
    (21, 'Giày Nike Air Max 270', 'Giày thể thao đệm khí Air êm ái', 'Lau bằng khăn ẩm, tránh ngâm nước', 'Đế Air Max 270, thân lưới thoáng khí', NULL, 'Việt Nam', 3829000.00, 1, 25, 5, 'IN_STOCK', '/uploads/nike_airmax.jpg', NOW(6) - INTERVAL 9 DAY, NOW(6) - INTERVAL 9 DAY, 2756880.00, 3829000.00, 'Nike', 4.7, 0, 'SKU-NIKE-AM270', 58, 97),
    (22, 'Serum The Ordinary Niacinamide 10% + Zinc 1% 30ml', 'Serum giảm dầu, se khít lỗ chân lông', 'Dùng 2-3 giọt sau bước làm sạch', 'Niacinamide 10%, kẽm 1%', '24 tháng', 'Canada', 280000.00, 1, 95, 10, 'IN_STOCK', '/uploads/ordinary_serum.jpg', NOW(6) - INTERVAL 8 DAY, NOW(6) - INTERVAL 8 DAY, 201600.00, 280000.00, 'The Ordinary', 4.6, 0, 'SKU-ORD-NIA30', 140, 420),
    (23, 'Máy xay sinh tố Panasonic MX-EX1511', 'Máy xay sinh tố cối thủy tinh 1.5L', 'Không xay quá 1 phút liên tục', 'Lưỡi dao thép không gỉ, 2 tốc độ', NULL, 'Malaysia', 1050000.00, 1, 35, 5, 'IN_STOCK', '/uploads/panasonic_blender.jpg', NOW(6) - INTERVAL 7 DAY, NOW(6) - INTERVAL 7 DAY, 756000.00, 1050000.00, 'Panasonic', 4.5, 0, 'SKU-PAN-MX1511', 23, 44),
    (24, 'Nước mắm Phú Quốc 40 độ đạm 500ml', 'Nước mắm cá cơm truyền thống', 'Đậy kín nắp sau khi dùng', 'Ủ chượp tự nhiên 12 tháng', '24 tháng', 'Việt Nam', 95000.00, 1, 120, 20, 'IN_STOCK', '/uploads/phuquoc_fishsauce.jpg', NOW(6) - INTERVAL 6 DAY, NOW(6) - INTERVAL 6 DAY, 68400.00, 95000.00, 'Phú Quốc', 4.7, 0, 'SKU-PQ-FS500', 39, 190),
    (25, 'Điện thoại Samsung Galaxy S23 256GB', 'Điện thoại flagship nhỏ gọn camera 50MP', 'Sạc nhanh 25W qua USB-C', 'Snapdragon 8 Gen 2, màn hình 120Hz', NULL, 'Hàn Quốc', 18990000.00, 1, 20, 3, 'IN_STOCK', '/uploads/samsung_s23.jpg', NOW(6) - INTERVAL 5 DAY, NOW(6) - INTERVAL 5 DAY, 13672800.00, 16711200.00, 'Samsung', 4.8, 12, 'SKU-SS-S23-256', 66, 88),
    (26, 'Bàn ủi hơi nước Tefal FV1844', 'Bàn ủi hơi nước mặt đế chống dính', 'Dùng nước sạch, xả cặn định kỳ', 'Công suất 2000W, phun hơi mạnh', NULL, 'Pháp', 690000.00, 1, 45, 5, 'IN_STOCK', '/uploads/tefal_iron.jpg', NOW(6) - INTERVAL 4 DAY, NOW(6) - INTERVAL 4 DAY, 496800.00, 690000.00, 'Tefal', 4.5, 0, 'SKU-TEF-FV1844', 18, 52),
    (27, 'Áo khoác Uniqlo Ultra Light Down', 'Áo khoác lông vũ siêu nhẹ gấp gọn', 'Giặt tay hoặc giặt máy chế độ nhẹ', 'Lông vũ cao cấp, chống thấm nhẹ', NULL, 'Việt Nam', 1471000.00, 1, 50, 5, 'IN_STOCK', '/uploads/uniqlo_jacket.jpg', NOW(6) - INTERVAL 3 DAY, NOW(6) - INTERVAL 3 DAY, 1059120.00, 1471000.00, 'Uniqlo', 4.7, 0, 'SKU-UNI-ULD', 34, 70),
    (28, 'Sữa tươi Vinamilk 100% không đường (thùng 48 hộp 180ml)', 'Sữa tươi tiệt trùng nguyên chất', 'Bảo quản nơi khô mát, dùng ngay sau khi mở', 'Không đường, giàu canxi', '6 tháng', 'Việt Nam', 372000.00, 1, 110, 15, 'IN_STOCK', '/uploads/vinamilk_milk.jpg', NOW(6) - INTERVAL 2 DAY, NOW(6) - INTERVAL 2 DAY, 267840.00, 372000.00, 'Vinamilk', 4.8, 0, 'SKU-VNM-48', 102, 610),
    (29, 'Ấm siêu tốc Xiaomi Mi Kettle 1.5L', 'Ấm đun nước siêu tốc thép không gỉ', 'Không đun khi ấm cạn nước', 'Tự ngắt khi sôi, công suất 1800W', NULL, 'Trung Quốc', 450000.00, 1, 60, 10, 'IN_STOCK', '/uploads/xiaomi_kettle.jpg', NOW(6) - INTERVAL 1 DAY, NOW(6) - INTERVAL 1 DAY, 324000.00, 450000.00, 'Xiaomi', 4.6, 0, 'SKU-XMI-KETTLE', 47, 135),
    (30, 'Áo sơ mi Zara Oxford', 'Áo sơ mi vải Oxford form regular', 'Giặt máy ở 30°C, ủi nhiệt độ trung bình', 'Vải cotton Oxford, cổ button-down', NULL, 'Bangladesh', 899000.00, 1, 40, 5, 'IN_STOCK', '/uploads/zara_shirt.jpg', NOW(6) - INTERVAL 0 DAY, NOW(6) - INTERVAL 0 DAY, 647280.00, 899000.00, 'Zara', 4.4, 0, 'SKU-ZARA-OXF', 21, 48);

INSERT IGNORE INTO product_category (product_id, category_id) VALUES
    (1, 1),
    (2, 3),
    (3, 4),
    (4, 2),
    (5, 1),
    (6, 5),
    (7, 4),
    (8, 5),
    (9, 1),
    (10, 3),
    (11, 2),
    (12, 4),
    (13, 5),
    (14, 1),
    (15, 5),
    (16, 2),
    (17, 1),
    (18, 3),
    (19, 5),
    (20, 4),
    (21, 2),
    (22, 5),
    (23, 3),
    (24, 4),
    (25, 1),
    (26, 3),
    (27, 2),
    (28, 4),
    (29, 3),
    (30, 2);

INSERT IGNORE INTO users (user_id, username, email, password, created_at, updated_at, is_deleted, role, status, phone_number, birthday, address1, address2) VALUES
    (1, 'admin', 'admin@aurashop.vn', '$2a$12$uWVXJtWlbgYF1l8UwtSIh.UslPLjGUzBdn8wMFy2cjCZko5JIieca', NOW(6), NOW(6), b'0', 'ADMIN', 'ACTIVE', '0900000001', '1990-01-01', 'Hà Nội', NULL),
    (2, 'staff', 'staff@aurashop.vn', '$2a$12$uWVXJtWlbgYF1l8UwtSIh.UslPLjGUzBdn8wMFy2cjCZko5JIieca', NOW(6), NOW(6), b'0', 'STAFF', 'ACTIVE', '0900000002', '1995-05-05', 'Hà Nội', NULL),
    (3, 'customer', 'customer@aurashop.vn', '$2a$12$uWVXJtWlbgYF1l8UwtSIh.UslPLjGUzBdn8wMFy2cjCZko5JIieca', NOW(6), NOW(6), b'0', 'CUSTOMER', 'ACTIVE', '0900000003', '2000-10-10', 'TP. Hồ Chí Minh', NULL);

INSERT IGNORE INTO staff (staff_id, firstname, lastname) VALUES
    (1, 'Quản Trị', 'Viên'),
    (2, 'Nhân Viên', 'Vận Hành');

INSERT IGNORE INTO customer (customer_id, firstname, lastname) VALUES
    (3, 'Khách Hàng', 'Mẫu');

INSERT IGNORE INTO voucher (code, type, value, max_discount, min_order_amount, usage_limit, per_user_limit, used_count, starts_at, expires_at, active) VALUES
    ('AURA10', 'PERCENT', 10.00, 50000.00, 200000.00, 500, 2, 0, DATE_SUB(NOW(6), INTERVAL 1 DAY), DATE_ADD(NOW(6), INTERVAL 365 DAY), b'1'),
    ('AURA50K', 'FIXED', 50000.00, 50000.00, 300000.00, 200, 1, 0, DATE_SUB(NOW(6), INTERVAL 1 DAY), DATE_ADD(NOW(6), INTERVAL 365 DAY), b'1'),
    ('FREESHIP', 'FREE_SHIPPING', 35000.00, 35000.00, 150000.00, 500, 3, 0, DATE_SUB(NOW(6), INTERVAL 1 DAY), DATE_ADD(NOW(6), INTERVAL 365 DAY), b'1');

UPDATE product
SET slug = CONCAT('sp-', product_id),
    search_text = LOWER(CONCAT_WS(' ', name, COALESCE(brand, ''), description))
WHERE slug IS NULL;
-- The app replaces these sp-<id> placeholders with name-based slugs at startup (ProductSlugBackfill).

INSERT IGNORE INTO product_image (image_id, product_id, url, thumbnail_url, sort_order, created_at) VALUES
    (1, 1, '/uploads/sony_wh1000xm5.jpg', '/uploads/sony_wh1000xm5.jpg', 0, NOW(6)),
    (2, 2, '/uploads/philips_airfryer.jpg', '/uploads/philips_airfryer.jpg', 0, NOW(6)),
    (3, 5, '/uploads/apple_watch8.jpg', '/uploads/apple_watch8.jpg', 0, NOW(6));

INSERT IGNORE INTO payment (payment_id, payment_type, created_at, user_id) VALUES
    (1001, 'CASH_ON_DELIVERY', NOW(6) - INTERVAL 10 DAY, 3);

INSERT IGNORE INTO `order` (order_id, subtotal, discount, shipping_fee, tax, grand_total, status, payment_status, paid_at, created_at, updated_at, customer_id, payment_id, shipping_address, recipient_name, phone_number, street_address, ward_name, district_name, province_name, voucher_code) VALUES
    (1001, 8575000.00, 0.00, 0.00, 0.00, 8575000.00, 'COMPLETED', 'PAID', NOW(6) - INTERVAL 9 DAY, NOW(6) - INTERVAL 10 DAY, NOW(6) - INTERVAL 9 DAY, 3, 1001, '123 Nguyễn Huệ, Phường Bến Nghé, TP. Hồ Chí Minh', 'Khách Hàng Mẫu', '0900000003', '123 Nguyễn Huệ', 'Phường Bến Nghé', 'Quận 1', 'Thành phố Hồ Chí Minh', NULL);

INSERT IGNORE INTO order_detail (order_detail_id, order_id, product_id, quantity, unit_price, line_total) VALUES
    (1001, 1001, 1, 1, 7990000.00, 7990000.00),
    (1002, 1001, 4, 1, 585000.00, 585000.00);

INSERT IGNORE INTO product_review (review_id, product_id, user_id, order_id, rating, title, content, image_url, hidden, created_at) VALUES
    (1, 1, 3, 1001, 5, 'Chống ồn rất tốt', 'Tai nghe êm tai, pin dùng cả tuần mới phải sạc lại.', '/uploads/sony_wh1000xm5.jpg', b'0', NOW(6) - INTERVAL 8 DAY),
    (2, 4, 3, 1001, 5, 'Vải mát thoáng khí', 'Áo mặc thoải mái, form chuẩn đúng như mô tả.', NULL, b'0', NOW(6) - INTERVAL 8 DAY);

INSERT IGNORE INTO banner (banner_id, title, subtitle, image_url, link_url, position, sort_order, active) VALUES
    (1, 'Âm thanh đỉnh cao Sony WH-1000XM5', 'Chống ồn chủ động AI — Giảm thêm với mã AURA10', '/uploads/sony_wh1000xm5.jpg', '/product/list?category_id=6', 'HOME_HERO', 1, b'1'),
    (2, 'Flagship Samsung Galaxy S23', 'Ưu đãi trả góp & Freeship đơn từ 300K với mã FREESHIP', '/uploads/samsung_s23.jpg', '/product/list?category_id=7', 'HOME_HERO', 2, b'1');
