-- ============================================================
-- V10__split_admin_and_bgh_roles.sql
-- Tách riêng vai trò Quản trị viên (ADMIN) và Ban Giám Hiệu (BGH)
-- để Admin toàn quyền phân chia quyền hạn cho các role khác
-- ============================================================

UPDATE roles
SET name = 'Quản trị viên (Admin)'
WHERE code = 'ADMIN';

INSERT INTO roles (code, name)
VALUES ('BGH', 'Ban Giám Hiệu')
ON CONFLICT (code) DO NOTHING;

-- Cấp các quyền nghiệp vụ mặc định cho Ban Giám Hiệu (Admin có thể điều chỉnh tại /admin/roles)
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.code = 'BGH'
  AND p.code IN ('NQ52_ACCESS', 'NQ52_REVIEW')
ON CONFLICT DO NOTHING;
