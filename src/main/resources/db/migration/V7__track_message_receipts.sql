-- Mỗi bên đã nhận và đã xem tới tin số mấy, 0 là chưa tin nào. Id của tin luôn tăng nên một số là đủ cho cả hội thoại.
ALTER TABLE conversations
    ADD COLUMN delivered_to_customer BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN seen_by_customer      BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN delivered_to_staff    BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN seen_by_staff         BIGINT NOT NULL DEFAULT 0;
