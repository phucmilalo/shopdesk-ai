CREATE EXTENSION IF NOT EXISTS vector;

-- Tên bảng và cột theo mặc định của Spring AI. metadata chứa shop_id, document_id và title.
CREATE TABLE vector_store (
    id        UUID PRIMARY KEY,
    content   TEXT        NOT NULL,
    metadata  JSONB       NOT NULL,
    -- 768 phải bằng số chiều cấu hình cho mô hình embedding
    embedding VECTOR(768) NOT NULL
);

-- Lọc theo shop trước rồi so chính xác mọi đoạn của shop đó. Cố ý không dùng index HNSW:
-- HNSW lấy các đoạn gần nhất của mọi shop rồi mới lọc, nên shop nhỏ có thể không nhận được kết quả nào.
CREATE INDEX idx_vector_store_metadata ON vector_store USING gin (metadata jsonb_path_ops);

-- Tài liệu lưu trước đây chưa có embedding. Ứng dụng xử lý mọi tài liệu PROCESSING khi khởi động.
UPDATE documents SET status = 'PROCESSING';
