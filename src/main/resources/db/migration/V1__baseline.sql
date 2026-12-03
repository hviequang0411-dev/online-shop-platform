CREATE TABLE users (
    user_id INT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    email VARCHAR(100) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    role VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    phone_number VARCHAR(50) NOT NULL,
    birthday DATE NULL,
    address1 VARCHAR(255) NULL,
    address2 VARCHAR(255) NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE customer (
    customer_id INT NOT NULL PRIMARY KEY,
    firstname VARCHAR(50) NOT NULL,
    lastname VARCHAR(50) NOT NULL,
    CONSTRAINT fk_customer_user FOREIGN KEY (customer_id) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE staff (
    staff_id INT NOT NULL PRIMARY KEY,
    firstname VARCHAR(50) NOT NULL,
    lastname VARCHAR(50) NOT NULL,
    CONSTRAINT fk_staff_user FOREIGN KEY (staff_id) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE provinces (
    province_code VARCHAR(20) NOT NULL PRIMARY KEY,
    name VARCHAR(255) NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE ward (
    ward_code VARCHAR(20) NOT NULL PRIMARY KEY,
    name VARCHAR(255) NULL,
    province_code VARCHAR(20) NULL,
    CONSTRAINT fk_ward_province FOREIGN KEY (province_code) REFERENCES provinces (province_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE user_address (
    user_address_id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NULL,
    recipient_name VARCHAR(255) NULL,
    phone_number VARCHAR(255) NULL,
    street_address VARCHAR(255) NULL,
    ward_code VARCHAR(20) NULL,
    CONSTRAINT fk_user_address_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_user_address_ward FOREIGN KEY (ward_code) REFERENCES ward (ward_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE password_reset_tokens (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    token VARCHAR(255) NOT NULL UNIQUE,
    user_id INT NOT NULL,
    expiry_date DATETIME(6) NOT NULL,
    used BIT(1) NOT NULL DEFAULT b'0',
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_password_reset_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE supplier (
    supplier_id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NULL,
    phone VARCHAR(20) NULL,
    address VARCHAR(500) NULL,
    region VARCHAR(500) NULL,
    product_type VARCHAR(100) NULL,
    status VARCHAR(20) NOT NULL,
    notes VARCHAR(1000) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE category (
    category_id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE product (
    product_id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    description VARCHAR(255) NOT NULL,
    instruc VARCHAR(255) NULL,
    feature VARCHAR(255) NULL,
    expiry VARCHAR(255) NULL,
    origin VARCHAR(255) NULL,
    price DECIMAL(18,2) NOT NULL,
    supplier_id INT NULL,
    quantity INT NULL,
    min_quantity INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL,
    image_url VARCHAR(255) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    import_price DECIMAL(18,2) NOT NULL,
    sale_price DECIMAL(18,2) NOT NULL,
    brand VARCHAR(255) NULL,
    rating DOUBLE NOT NULL DEFAULT 0,
    discount INT NOT NULL DEFAULT 0,
    sku VARCHAR(50) NULL,
    review_count INT NOT NULL DEFAULT 0,
    sold_count INT NOT NULL DEFAULT 0,
    CONSTRAINT fk_product_supplier FOREIGN KEY (supplier_id) REFERENCES supplier (supplier_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE product_category (
    product_id INT NOT NULL,
    category_id INT NOT NULL,
    PRIMARY KEY (product_id, category_id),
    CONSTRAINT fk_pc_product FOREIGN KEY (product_id) REFERENCES product (product_id),
    CONSTRAINT fk_pc_category FOREIGN KEY (category_id) REFERENCES category (category_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE favorite (
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    product_id INT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_favorite_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_favorite_product FOREIGN KEY (product_id) REFERENCES product (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE cart_item (
    cart_item_id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    product_id INT NOT NULL,
    quantity INT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_cart_item_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_cart_item_product FOREIGN KEY (product_id) REFERENCES product (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE payment (
    payment_id INT AUTO_INCREMENT PRIMARY KEY,
    payment_type VARCHAR(30) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    user_id INT NOT NULL,
    CONSTRAINT fk_payment_user FOREIGN KEY (user_id) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `order` (
    order_id INT AUTO_INCREMENT PRIMARY KEY,
    total DOUBLE NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    payment_id INT NOT NULL,
    shipping_address VARCHAR(255) NOT NULL,
    recipient_name VARCHAR(255) NOT NULL,
    phone_number VARCHAR(255) NOT NULL,
    street_address VARCHAR(255) NOT NULL,
    ward_name VARCHAR(255) NOT NULL,
    district_name VARCHAR(255) NOT NULL,
    province_name VARCHAR(255) NOT NULL,
    CONSTRAINT fk_order_payment FOREIGN KEY (payment_id) REFERENCES payment (payment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE order_detail (
    order_detail_id INT AUTO_INCREMENT PRIMARY KEY,
    order_id INT NOT NULL,
    product_id INT NOT NULL,
    total_price DECIMAL(18,2) NULL,
    quantity INT NULL,
    CONSTRAINT fk_order_detail_order FOREIGN KEY (order_id) REFERENCES `order` (order_id),
    CONSTRAINT fk_order_detail_product FOREIGN KEY (product_id) REFERENCES product (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE `transaction` (
    trans_id INT AUTO_INCREMENT PRIMARY KEY,
    order_id INT NULL,
    payment_id INT NULL,
    amount DECIMAL(18,2) NULL,
    status VARCHAR(20) NOT NULL,
    verification_code VARCHAR(255) NULL,
    card_full_name VARCHAR(255) NULL,
    card_number VARCHAR(255) NULL,
    cvv VARCHAR(255) NULL,
    expiry_month VARCHAR(255) NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_transaction_order FOREIGN KEY (order_id) REFERENCES `order` (order_id),
    CONSTRAINT fk_transaction_payment FOREIGN KEY (payment_id) REFERENCES payment (payment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE report_issue (
    report_id INT AUTO_INCREMENT PRIMARY KEY,
    customer_id INT NOT NULL,
    staff_id INT NULL,
    issue_type VARCHAR(30) NOT NULL,
    title VARCHAR(100) NOT NULL,
    img_url VARCHAR(1000) NULL,
    description VARCHAR(1000) NOT NULL,
    status VARCHAR(30) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    resolved_at DATETIME(6) NULL,
    CONSTRAINT fk_report_issue_customer FOREIGN KEY (customer_id) REFERENCES customer (customer_id),
    CONSTRAINT fk_report_issue_staff FOREIGN KEY (staff_id) REFERENCES staff (staff_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE report_response (
    report_response_id INT AUTO_INCREMENT PRIMARY KEY,
    report_id INT NOT NULL,
    response VARCHAR(1000) NULL,
    staff_id INT NULL,
    CONSTRAINT fk_report_response_report FOREIGN KEY (report_id) REFERENCES report_issue (report_id),
    CONSTRAINT fk_report_response_staff FOREIGN KEY (staff_id) REFERENCES staff (staff_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE voucher (
    voucher_id INT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    discount_amount DECIMAL(18,2) NOT NULL,
    expiration_date DATETIME(6) NOT NULL,
    is_used BIT(1) NOT NULL DEFAULT b'0',
    customer_id INT NOT NULL,
    product_id INT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_voucher_customer FOREIGN KEY (customer_id) REFERENCES customer (customer_id),
    CONSTRAINT fk_voucher_product FOREIGN KEY (product_id) REFERENCES product (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
