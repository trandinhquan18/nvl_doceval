-- ============================================================
-- V5__update_departments_and_user_profile.sql
-- Thêm Ngày sinh, Chức vụ/Chức danh cho users & chuẩn hoá 7 tổ chuyên môn
-- ============================================================

-- 1. Thêm cột ngày sinh và chức vụ/chức danh
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS date_of_birth  DATE         NULL,
    ADD COLUMN IF NOT EXISTS position_title VARCHAR(200) NULL;

-- 2. Thêm 7 tổ chuyên môn chuẩn (giữ nguyên nếu đã có)
INSERT INTO departments (name) VALUES
    ('Tổ Văn Phòng'),
    ('Tổ Toán-Tin'),
    ('Tổ Ngữ Văn-GDCD'),
    ('Tổ Tiếng Anh'),
    ('Tổ KHTN-Công Nghệ'),
    ('Tổ Lịch Sử-Địa Lí'),
    ('Tổ Nghệ Thuật-GDTC')
ON CONFLICT (name) DO NOTHING;

-- 3. Ánh xạ dữ liệu từ tổ cũ (nếu có) sang 7 tổ mới trước khi xoá tổ cũ
DO $$
DECLARE
    v_toan_tin  BIGINT;
    v_van_gdcd  BIGINT;
    v_tieng_anh BIGINT;
    v_khtn_cn   BIGINT;
    v_su_dia    BIGINT;
    v_nghe_gdtc BIGINT;
BEGIN
    SELECT id INTO v_toan_tin  FROM departments WHERE name = 'Tổ Toán-Tin';
    SELECT id INTO v_van_gdcd  FROM departments WHERE name = 'Tổ Ngữ Văn-GDCD';
    SELECT id INTO v_tieng_anh FROM departments WHERE name = 'Tổ Tiếng Anh';
    SELECT id INTO v_khtn_cn   FROM departments WHERE name = 'Tổ KHTN-Công Nghệ';
    SELECT id INTO v_su_dia    FROM departments WHERE name = 'Tổ Lịch Sử-Địa Lí';
    SELECT id INTO v_nghe_gdtc FROM departments WHERE name = 'Tổ Nghệ Thuật-GDTC';

    UPDATE users SET department_id = v_toan_tin  WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Toán học', 'Tin học'));
    UPDATE users SET department_id = v_van_gdcd  WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Ngữ văn', 'Giáo dục công dân'));
    UPDATE users SET department_id = v_tieng_anh WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Tiếng Anh'));
    UPDATE users SET department_id = v_khtn_cn   WHERE department_id IN (SELECT id FROM departments WHERE name IN ('KHTN', 'Công nghệ'));
    UPDATE users SET department_id = v_su_dia    WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Lịch sử và Địa lý'));
    UPDATE users SET department_id = v_nghe_gdtc WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Thể dục', 'Âm nhạc', 'Mỹ thuật', 'Giáo dục địa phương', 'Hoạt động trải nghiệm, hướng nghiệp'));

    UPDATE nq52_evaluations SET department_id = v_toan_tin  WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Toán học', 'Tin học'));
    UPDATE nq52_evaluations SET department_id = v_van_gdcd  WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Ngữ văn', 'Giáo dục công dân'));
    UPDATE nq52_evaluations SET department_id = v_tieng_anh WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Tiếng Anh'));
    UPDATE nq52_evaluations SET department_id = v_khtn_cn   WHERE department_id IN (SELECT id FROM departments WHERE name IN ('KHTN', 'Công nghệ'));
    UPDATE nq52_evaluations SET department_id = v_su_dia    WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Lịch sử và Địa lý'));
    UPDATE nq52_evaluations SET department_id = v_nghe_gdtc WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Thể dục', 'Âm nhạc', 'Mỹ thuật', 'Giáo dục địa phương', 'Hoạt động trải nghiệm, hướng nghiệp'));

    UPDATE nq52_work_results SET department_id = v_toan_tin  WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Toán học', 'Tin học'));
    UPDATE nq52_work_results SET department_id = v_van_gdcd  WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Ngữ văn', 'Giáo dục công dân'));
    UPDATE nq52_work_results SET department_id = v_tieng_anh WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Tiếng Anh'));
    UPDATE nq52_work_results SET department_id = v_khtn_cn   WHERE department_id IN (SELECT id FROM departments WHERE name IN ('KHTN', 'Công nghệ'));
    UPDATE nq52_work_results SET department_id = v_su_dia    WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Lịch sử và Địa lý'));
    UPDATE nq52_work_results SET department_id = v_nghe_gdtc WHERE department_id IN (SELECT id FROM departments WHERE name IN ('Thể dục', 'Âm nhạc', 'Mỹ thuật', 'Giáo dục địa phương', 'Hoạt động trải nghiệm, hướng nghiệp'));
END $$;

-- 4. Xoá các tổ chuyên môn cũ
DELETE FROM departments
WHERE name NOT IN (
    'Tổ Văn Phòng',
    'Tổ Toán-Tin',
    'Tổ Ngữ Văn-GDCD',
    'Tổ Tiếng Anh',
    'Tổ KHTN-Công Nghệ',
    'Tổ Lịch Sử-Địa Lí',
    'Tổ Nghệ Thuật-GDTC'
);
