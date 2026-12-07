-- Order state machine: PROCESSING becomes CONFIRMED, payment status is tracked apart from the
-- fulfilment status, and every status change is recorded.

UPDATE `order` SET status = 'CONFIRMED' WHERE status = 'PROCESSING';

ALTER TABLE `order`
    ADD COLUMN payment_status VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
    ADD COLUMN paid_at DATETIME(6) NULL;

UPDATE `order` o
SET o.payment_status = 'PAID',
    o.paid_at = (SELECT MIN(t.created_at) FROM `transaction` t WHERE t.order_id = o.order_id AND t.status = 'SUCCESS')
WHERE EXISTS (SELECT 1 FROM `transaction` t WHERE t.order_id = o.order_id AND t.status = 'SUCCESS');

UPDATE `order`
SET payment_status = 'PAID',
    paid_at = updated_at
WHERE status = 'DELIVERED' AND payment_status = 'UNPAID';

CREATE TABLE order_status_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id INT NOT NULL,
    from_status VARCHAR(20) NULL,
    to_status VARCHAR(20) NOT NULL,
    changed_by INT NULL,
    changed_by_name VARCHAR(100) NULL,
    note VARCHAR(255) NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_osh_order FOREIGN KEY (order_id) REFERENCES `order` (order_id),
    CONSTRAINT fk_osh_user FOREIGN KEY (changed_by) REFERENCES users (user_id),
    INDEX idx_osh_order (order_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO order_status_history (order_id, from_status, to_status, note, created_at)
SELECT order_id, NULL, 'PENDING', 'Đặt hàng', created_at FROM `order`;

INSERT INTO order_status_history (order_id, from_status, to_status, note, created_at)
SELECT order_id, 'PENDING', status, 'Trạng thái trước khi có lịch sử', updated_at
FROM `order` WHERE status <> 'PENDING';

CREATE INDEX idx_order_status_payment_created ON `order` (status, payment_status, created_at);
