RENAME TABLE voucher TO voucher_legacy;

CREATE TABLE voucher (
    voucher_id INT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(50) NOT NULL,
    type VARCHAR(20) NOT NULL,
    value DECIMAL(15, 2) NOT NULL,
    max_discount DECIMAL(15, 2) NULL,
    min_order_amount DECIMAL(15, 2) NOT NULL DEFAULT 0.00,
    usage_limit INT NULL,
    per_user_limit INT NOT NULL DEFAULT 1,
    used_count INT NOT NULL DEFAULT 0,
    starts_at DATETIME(6) NULL,
    expires_at DATETIME(6) NULL,
    active BIT(1) NOT NULL DEFAULT b'1',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_voucher_new_code UNIQUE (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE voucher_usage (
    voucher_usage_id INT AUTO_INCREMENT PRIMARY KEY,
    voucher_id INT NOT NULL,
    user_id INT NOT NULL,
    order_id INT NOT NULL,
    used_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    released_at DATETIME(6) NULL,
    CONSTRAINT uk_voucher_usage_order UNIQUE (order_id),
    INDEX idx_voucher_usage_voucher_user (voucher_id, user_id),
    CONSTRAINT fk_voucher_usage_voucher FOREIGN KEY (voucher_id) REFERENCES voucher (voucher_id),
    CONSTRAINT fk_voucher_usage_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_voucher_usage_order FOREIGN KEY (order_id) REFERENCES `order` (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE `order`
    ADD COLUMN voucher_code VARCHAR(50) NULL;
