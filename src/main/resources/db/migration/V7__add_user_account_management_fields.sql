-- ============================================================
-- V7__add_user_account_management_fields.sql
-- Bổ sung thông tin quản lý tài khoản: Mã định danh Bộ GD&ĐT,
-- Loại tài khoản, Thời gian đổi mật khẩu, Ngày hết hạn, Đã đổi mật khẩu
-- ============================================================

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS moet_id             VARCHAR(50) NULL,
    ADD COLUMN IF NOT EXISTS account_type        VARCHAR(50) NOT NULL DEFAULT 'Tài khoản thường',
    ADD COLUMN IF NOT EXISTS password_changed_at TIMESTAMP   NULL,
    ADD COLUMN IF NOT EXISTS password_expires_at TIMESTAMP   NULL,
    ADD COLUMN IF NOT EXISTS password_changed    BOOLEAN     NOT NULL DEFAULT FALSE;
