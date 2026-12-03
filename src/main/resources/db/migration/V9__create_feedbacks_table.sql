-- ============================================================
-- V9__create_feedbacks_table.sql
-- Bảng Hòm thư Góp ý & Báo lỗi hệ thống
-- ============================================================

CREATE TABLE feedbacks (
    id            BIGSERIAL PRIMARY KEY,
    user_id       BIGINT       NOT NULL,
    category      VARCHAR(50)  NOT NULL DEFAULT 'GOP_Y',
    subject       VARCHAR(255) NOT NULL,
    content       TEXT         NOT NULL,
    status        VARCHAR(30)  NOT NULL DEFAULT 'NEW',
    admin_reply   TEXT         NULL,
    replied_by_id BIGINT       NULL,
    replied_at    TIMESTAMP    NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_feedback_user       FOREIGN KEY (user_id)       REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_feedback_replied_by FOREIGN KEY (replied_by_id) REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX ix_feedbacks_user   ON feedbacks(user_id);
CREATE INDEX ix_feedbacks_status ON feedbacks(status);
