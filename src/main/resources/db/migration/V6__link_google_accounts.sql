-- Mã tài khoản (sub) mà Google cam kết không đổi và không cấp lại, tối đa 255 ký tự. Không dùng email để nối,
-- vì email lúc đăng ký chưa được xác minh. Nhiều dòng NULL không vi phạm UNIQUE.
ALTER TABLE users ADD COLUMN google_sub VARCHAR(255) UNIQUE;
