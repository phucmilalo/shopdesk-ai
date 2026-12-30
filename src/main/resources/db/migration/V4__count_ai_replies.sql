-- Mỗi shop mỗi ngày một dòng, nên sang ngày mới tự đếm lại từ đầu mà không cần tác vụ dọn dẹp
CREATE TABLE ai_replies (
    shop_id BIGINT  NOT NULL REFERENCES shops (id),
    day     DATE    NOT NULL,
    used    INTEGER NOT NULL,
    PRIMARY KEY (shop_id, day)
);
