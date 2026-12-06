ALTER TABLE `order`
    ADD COLUMN idempotency_key VARCHAR(64) NULL,
    ADD CONSTRAINT uk_order_customer_idempotency UNIQUE (customer_id, idempotency_key);
