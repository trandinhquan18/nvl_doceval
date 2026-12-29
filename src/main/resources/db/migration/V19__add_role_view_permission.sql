-- Thêm quyền chỉ xem danh sách vai trò & quyền hạn (không cho phép thêm/sửa/xoá)
INSERT INTO permissions (code)
VALUES ('ROLE_VIEW')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.code = 'ADMIN' AND p.code = 'ROLE_VIEW'
ON CONFLICT DO NOTHING;
