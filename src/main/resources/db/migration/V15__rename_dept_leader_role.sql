-- ============================================================
-- V15__rename_dept_leader_role.sql
-- Đổi tên hiển thị vai trò DEPT_LEADER thành Tổ trưởng/Tổ phó chuyên môn
-- ============================================================

UPDATE roles
SET name = 'Tổ trưởng/Tổ phó chuyên môn'
WHERE code = 'DEPT_LEADER';
