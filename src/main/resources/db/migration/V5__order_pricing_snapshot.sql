ALTER TABLE `order`
    ADD COLUMN subtotal DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN discount DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN shipping_fee DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN tax DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN grand_total DECIMAL(15,2) NOT NULL DEFAULT 0.00;

UPDATE `order`
SET subtotal = ROUND(CAST(total AS DECIMAL(15,2)), 2),
    tax = ROUND(CAST(total AS DECIMAL(15,2)) * 0.08, 2),
    grand_total = ROUND(CAST(total AS DECIMAL(15,2)) * 1.08, 2);

ALTER TABLE `order` DROP COLUMN total;

ALTER TABLE order_detail
    ADD COLUMN unit_price DECIMAL(15,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN line_total DECIMAL(15,2) NOT NULL DEFAULT 0.00;

UPDATE order_detail
SET unit_price = COALESCE(CAST(total_price AS DECIMAL(15,2)), 0.00),
    line_total = COALESCE(CAST(total_price AS DECIMAL(15,2)), 0.00) * COALESCE(quantity, 0);

ALTER TABLE order_detail DROP COLUMN total_price;
