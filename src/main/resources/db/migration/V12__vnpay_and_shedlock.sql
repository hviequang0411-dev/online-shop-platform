UPDATE payment
SET payment_type = 'VNPAY'
WHERE payment_type IN ('CREDIT_CARD', 'DEBIT_CARD');

ALTER TABLE `transaction`
    DROP COLUMN card_full_name,
    DROP COLUMN expiry_month,
    ADD COLUMN gateway VARCHAR(30) NULL,
    ADD COLUMN gateway_txn_ref VARCHAR(100) NULL,
    ADD COLUMN response_code VARCHAR(20) NULL,
    ADD CONSTRAINT uk_transaction_gateway_txn_ref UNIQUE (gateway_txn_ref);

CREATE TABLE shedlock (
    name VARCHAR(64) NOT NULL PRIMARY KEY,
    lock_until TIMESTAMP(3) NOT NULL,
    locked_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    locked_by VARCHAR(255) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
