-- ============================================================
-- V8__add_nq52_signature_permission.sql
-- Thêm quyền NQ52_SIGNATURE để Admin có thể bật/tắt tính năng
-- Tài khoản chữ ký số & Ký số điện tử theo từng vai trò
-- ============================================================

INSERT INTO permissions (code) VALUES ('NQ52_SIGNATURE')
ON CONFLICT (code) DO NOTHING;
