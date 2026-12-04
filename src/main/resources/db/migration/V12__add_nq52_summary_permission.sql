-- ============================================================
-- V12__add_nq52_summary_permission.sql
-- Tách tính năng Tổng hợp xếp loại NQ52 thành quyền NQ52_SUMMARY
-- và chỉ gán mặc định cho vai trò Ban Giám Hiệu (BGH)
-- ============================================================

INSERT INTO permissions (code) VALUES ('NQ52_SUMMARY')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'NQ52_SUMMARY'
WHERE r.code = 'BGH'
ON CONFLICT DO NOTHING;
