-- ============================================================
-- V14__add_user_hr_fields.sql
-- Bổ sung 4 trường thông tin nhân sự cho người dùng (cho phép NULL):
--   - job_position     : Vị trí việc làm
--   - position_group   : Nhóm chức vụ
--   - contract_type    : Hình thức hợp đồng
--   - teaching_subject : Môn dạy
-- ============================================================

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS job_position     VARCHAR(200) NULL,
    ADD COLUMN IF NOT EXISTS position_group   VARCHAR(200) NULL,
    ADD COLUMN IF NOT EXISTS contract_type    VARCHAR(200) NULL,
    ADD COLUMN IF NOT EXISTS teaching_subject VARCHAR(200) NULL;
