ALTER TABLE `transaction`
    ADD COLUMN card_last4 VARCHAR(4) NULL,
    ADD COLUMN card_brand VARCHAR(30) NULL;

UPDATE `transaction`
SET card_last4 = RIGHT(REPLACE(card_number, '-', ''), 4)
WHERE card_number IS NOT NULL AND LENGTH(REPLACE(card_number, '-', '')) >= 4;

ALTER TABLE `transaction`
    DROP COLUMN cvv,
    DROP COLUMN card_number;
