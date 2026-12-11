-- Thêm quyền Thống kê & xuất nén toàn bộ hồ sơ NQ52 (.zip) và gán mặc định cho ADMIN
INSERT INTO permissions (code)
VALUES ('NQ52_ARCHIVE_EXPORT')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.code = 'ADMIN' AND p.code = 'NQ52_ARCHIVE_EXPORT'
ON CONFLICT DO NOTHING;
