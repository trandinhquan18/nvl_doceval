-- Bảng lưu danh sách nhân sự không làm phiếu đánh giá / xếp loại / tự đánh giá kết quả theo từng tháng, năm (VD: Không làm việc, nghỉ thai sản...)
CREATE TABLE IF NOT EXISTS nq52_exemptions (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    eval_month INT NOT NULL,
    eval_year INT NOT NULL,
    reason VARCHAR(255) NOT NULL DEFAULT 'Không làm việc',
    created_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_nq52_exemptions_user_period UNIQUE (user_id, eval_month, eval_year)
);

CREATE INDEX IF NOT EXISTS idx_nq52_exemptions_period ON nq52_exemptions (eval_year, eval_month);

-- Quyền quản lý danh sách nhân sự không đánh giá NQ52 (gán mặc định cho ADMIN và BGH)
INSERT INTO permissions (code)
VALUES ('NQ52_EXEMPTION')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r, permissions p
WHERE r.code IN ('ADMIN', 'BGH') AND p.code = 'NQ52_EXEMPTION'
ON CONFLICT DO NOTHING;
