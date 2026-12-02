-- ============================================================
-- V6__add_campus_phan_hieu_2.sql
-- Bổ sung Phân hiệu 2 vào danh sách điểm trường / phân hiệu
-- ============================================================

INSERT INTO campuses (name, is_default) VALUES
    ('Điểm trường chính', TRUE),
    ('Phân hiệu 1', FALSE),
    ('Phân hiệu 2', FALSE)
ON CONFLICT (name) DO NOTHING;
