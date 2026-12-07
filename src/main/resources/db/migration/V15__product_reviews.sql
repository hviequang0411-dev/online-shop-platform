CREATE TABLE product_review (
    review_id INT AUTO_INCREMENT PRIMARY KEY,
    product_id INT NOT NULL,
    user_id INT NOT NULL,
    order_id INT NOT NULL,
    rating INT NOT NULL,
    title VARCHAR(150) NULL,
    content TEXT NOT NULL,
    image_url VARCHAR(500) NULL,
    hidden BIT(1) NOT NULL DEFAULT b'0',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT chk_review_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT uk_review_order_product UNIQUE (order_id, product_id),
    CONSTRAINT fk_review_product FOREIGN KEY (product_id) REFERENCES product (product_id) ON DELETE CASCADE,
    CONSTRAINT fk_review_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_review_order FOREIGN KEY (order_id) REFERENCES `order` (order_id),
    INDEX idx_review_product_vis_created (product_id, hidden, created_at),
    INDEX idx_review_user_created (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
