-- ============================================================
-- V11__rename_teacher_role_to_gv_nv.sql
-- Đổi tên hiển thị vai trò TEACHER thành Giáo viên/ Nhân viên
-- ============================================================

UPDATE roles
SET name = 'Giáo viên/ Nhân viên'
WHERE code = 'TEACHER';
