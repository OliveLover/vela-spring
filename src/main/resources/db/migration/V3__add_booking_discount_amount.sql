-- bookings.total_amount는 이제 항상 할인 전 원가로 고정, 실제 청구액은 total_amount - discount_amount
ALTER TABLE bookings
    ADD COLUMN discount_amount INTEGER NOT NULL DEFAULT 0;
