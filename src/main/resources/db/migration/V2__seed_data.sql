-- ============================================================
-- V2__seed_data.sql — Dữ liệu khởi tạo ban đầu cho NVL_DocEval (PostgreSQL)
-- ============================================================

-- Phân hiệu
INSERT INTO campuses (name, is_default) VALUES ('Điểm trường chính', TRUE);
INSERT INTO campuses (name, is_default) VALUES ('Phân hiệu 1', FALSE);

-- Tổ chuyên môn
INSERT INTO departments (name) VALUES
('Toán học'),
('Ngữ văn'),
('Tiếng Anh'),
('KHTN'),
('Lịch sử và Địa lý'),
('Giáo dục công dân'),
('Tin học'),
('Công nghệ'),
('Thể dục'),
('Âm nhạc'),
('Mỹ thuật'),
('Giáo dục địa phương'),
('Hoạt động trải nghiệm, hướng nghiệp'),
('Tổ Văn Phòng');

-- Vai trò
INSERT INTO roles (code, name) VALUES ('ADMIN', 'Ban Giám Hiệu');
INSERT INTO roles (code, name) VALUES ('DEPT_LEADER', 'Tổ trưởng chuyên môn');
INSERT INTO roles (code, name) VALUES ('TEACHER', 'Giáo viên');

-- Quyền
INSERT INTO permissions (code) VALUES ('USER_VIEW');
INSERT INTO permissions (code) VALUES ('USER_CREATE');
INSERT INTO permissions (code) VALUES ('USER_UPDATE');
INSERT INTO permissions (code) VALUES ('USER_DELETE');
INSERT INTO permissions (code) VALUES ('USER_LOCK');
INSERT INTO permissions (code) VALUES ('ROLE_MANAGE');
INSERT INTO permissions (code) VALUES ('DEPARTMENT_MANAGE');
INSERT INTO permissions (code) VALUES ('CAMPUS_MANAGE');
INSERT INTO permissions (code) VALUES ('AUDIT_VIEW');
INSERT INTO permissions (code) VALUES ('NQ52_ACCESS');
INSERT INTO permissions (code) VALUES ('NQ52_REVIEW');

-- Gán toàn bộ quyền cho ADMIN
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r CROSS JOIN permissions p
WHERE r.code = 'ADMIN';

-- Gán quyền NQ52_ACCESS và NQ52_REVIEW cho DEPT_LEADER
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.code = 'DEPT_LEADER' AND p.code IN ('NQ52_ACCESS', 'NQ52_REVIEW');
