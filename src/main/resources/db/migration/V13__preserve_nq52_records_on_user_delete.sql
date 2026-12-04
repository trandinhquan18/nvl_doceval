-- ============================================================
-- V13__preserve_nq52_records_on_user_delete.sql
-- Tuân thủ Quy tắc lưu trữ 4.5a:
-- Khi xoá vĩnh viễn tài khoản user, giữ nguyên toàn bộ:
--   1. nq52_evaluations (Phiếu đánh giá Mẫu 03)
--   2. nq52_work_results (Bảng tự đánh giá Mẫu 01TKNV)
--   3. nq52_digital_signatures (Bản ghi chữ ký số)
-- bằng cách cho phép user_id / signer_id NULL và đổi FK sang ON DELETE SET NULL.
-- ============================================================

-- 1. nq52_evaluations
ALTER TABLE nq52_evaluations ALTER COLUMN user_id DROP NOT NULL;

ALTER TABLE nq52_evaluations DROP CONSTRAINT IF EXISTS fk_nq52_user;
ALTER TABLE nq52_evaluations
    ADD CONSTRAINT fk_nq52_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE nq52_evaluations DROP CONSTRAINT IF EXISTS fk_nq52_reviewer;
ALTER TABLE nq52_evaluations
    ADD CONSTRAINT fk_nq52_reviewer FOREIGN KEY (reviewer_id) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE nq52_evaluations DROP CONSTRAINT IF EXISTS fk_nq52_bgh_reviewer;
ALTER TABLE nq52_evaluations
    ADD CONSTRAINT fk_nq52_bgh_reviewer FOREIGN KEY (bgh_reviewer_id) REFERENCES users(id) ON DELETE SET NULL;

-- 2. nq52_work_results
ALTER TABLE nq52_work_results ALTER COLUMN user_id DROP NOT NULL;

ALTER TABLE nq52_work_results DROP CONSTRAINT IF EXISTS fk_nq52_wr_user;
ALTER TABLE nq52_work_results
    ADD CONSTRAINT fk_nq52_wr_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE nq52_work_results DROP CONSTRAINT IF EXISTS fk_nq52_wr_reviewer;
ALTER TABLE nq52_work_results
    ADD CONSTRAINT fk_nq52_wr_reviewer FOREIGN KEY (reviewer_id) REFERENCES users(id) ON DELETE SET NULL;

ALTER TABLE nq52_work_results DROP CONSTRAINT IF EXISTS fk_nq52_wr_bgh_reviewer;
ALTER TABLE nq52_work_results
    ADD CONSTRAINT fk_nq52_wr_bgh_reviewer FOREIGN KEY (bgh_reviewer_id) REFERENCES users(id) ON DELETE SET NULL;

-- 3. nq52_digital_signatures
ALTER TABLE nq52_digital_signatures ALTER COLUMN signer_id DROP NOT NULL;

ALTER TABLE nq52_digital_signatures DROP CONSTRAINT IF EXISTS fk_nq52_sig_user;
ALTER TABLE nq52_digital_signatures
    ADD CONSTRAINT fk_nq52_sig_user FOREIGN KEY (signer_id) REFERENCES users(id) ON DELETE SET NULL;
