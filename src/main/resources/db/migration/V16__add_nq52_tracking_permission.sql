-- Thêm quyền Theo dõi & thống kê tiến độ nộp phiếu NQ52 và gán mặc định cho ADMIN
INSERT INTO permissions (code)
VALUES ('NQ52_TRACKING')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.code = 'ADMIN' AND p.code = 'NQ52_TRACKING'
ON CONFLICT DO NOTHING;
