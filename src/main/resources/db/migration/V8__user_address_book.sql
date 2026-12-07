ALTER TABLE user_address
    ADD COLUMN label VARCHAR(50) NULL,
    ADD COLUMN is_default BIT(1) NOT NULL DEFAULT b'0',
    ADD COLUMN created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);

CREATE INDEX idx_user_address_user ON user_address (user_id, is_default);

ALTER TABLE `order` MODIFY COLUMN district_name VARCHAR(255) NULL;
UPDATE `order` SET district_name = NULL WHERE district_name = 'District';
