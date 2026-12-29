-- Thêm quyền xem tất cả phiếu & nội dung đánh giá của người dùng
INSERT INTO permissions (code)
VALUES ('NQ52_USER_FORMS_VIEW')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.code IN ('ADMIN', 'BGH') AND p.code = 'NQ52_USER_FORMS_VIEW'
ON CONFLICT DO NOTHING;
