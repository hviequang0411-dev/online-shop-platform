ALTER TABLE category
    ADD COLUMN parent_id INT NULL,
    ADD COLUMN slug VARCHAR(150) NULL,
    ADD CONSTRAINT fk_category_parent FOREIGN KEY (parent_id) REFERENCES category (category_id),
    ADD CONSTRAINT uk_category_slug UNIQUE (slug);

ALTER TABLE product
    MODIFY COLUMN description TEXT NOT NULL,
    ADD COLUMN slug VARCHAR(255) NULL,
    ADD COLUMN search_text TEXT NULL,
    ADD INDEX idx_product_slug (slug),
    ADD FULLTEXT INDEX ft_product_search_text (search_text);

CREATE TABLE product_image (
    image_id INT AUTO_INCREMENT PRIMARY KEY,
    product_id INT NOT NULL,
    url VARCHAR(255) NOT NULL,
    thumbnail_url VARCHAR(255) NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    INDEX idx_product_image_product_sort (product_id, sort_order),
    CONSTRAINT fk_product_image_product FOREIGN KEY (product_id) REFERENCES product (product_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

UPDATE category
SET slug = CONCAT('cat-', category_id)
WHERE slug IS NULL;

UPDATE product
SET slug = CONCAT('sp-', product_id),
    search_text = CONCAT_WS(' ', LOWER(name), LOWER(COALESCE(brand, '')), LOWER(description))
WHERE slug IS NULL;
