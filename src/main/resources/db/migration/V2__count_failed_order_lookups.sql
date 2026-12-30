-- Đếm trong database chứ không trong bộ nhớ, để khởi động lại ứng dụng không mở khóa cho người đang dò
ALTER TABLE conversations ADD COLUMN failed_order_lookups INTEGER NOT NULL DEFAULT 0;
