-- Thêm cột giới tính vào bảng users
ALTER TABLE users ADD COLUMN IF NOT EXISTS gender VARCHAR(20);
