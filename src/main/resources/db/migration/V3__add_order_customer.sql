ALTER TABLE `order` ADD COLUMN customer_id INT NULL;

UPDATE `order` o
JOIN payment p ON o.payment_id = p.payment_id
JOIN customer c ON p.user_id = c.customer_id
SET o.customer_id = c.customer_id
WHERE o.customer_id IS NULL;

ALTER TABLE `order`
    ADD CONSTRAINT fk_order_customer FOREIGN KEY (customer_id) REFERENCES customer (customer_id);
