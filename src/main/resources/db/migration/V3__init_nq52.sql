-- ============================================================
-- V3__init_nq52.sql — Toàn bộ bảng nghiệp vụ Nghị quyết 52 & Chữ ký số (PostgreSQL)
-- ============================================================

-- 1. Phiếu đánh giá, xếp loại chất lượng viên chức (Mẫu 03)
CREATE TABLE nq52_evaluations (
    id                         BIGSERIAL PRIMARY KEY,
    user_id                    BIGINT         NOT NULL,
    department_id              BIGINT         NOT NULL,
    evaluation_month           INT            NOT NULL,
    evaluation_year            INT            NOT NULL,
    status                     VARCHAR(30)    NOT NULL DEFAULT 'DRAFT',

    teacher_name_snapshot      VARCHAR(400)   NOT NULL,
    position_title             VARCHAR(200)   NOT NULL DEFAULT 'Giáo viên',
    work_unit                  VARCHAR(300)   NOT NULL DEFAULT 'Trường THCS Nguyễn Văn Linh',
    department_name_snapshot   VARCHAR(200)   NOT NULL,

    -- Điểm cá nhân tự chấm
    self_score_a               DECIMAL(5, 2)  NOT NULL DEFAULT 0.00,
    self_score_b               DECIMAL(5, 2)  NOT NULL DEFAULT 0.00,
    self_score_c_plus          DECIMAL(5, 2)  NOT NULL DEFAULT 0.00,
    self_score_c_minus         DECIMAL(5, 2)  NOT NULL DEFAULT 0.00,
    self_total_score           DECIMAL(5, 2)  NOT NULL DEFAULT 0.00,
    self_classification        VARCHAR(100)   NULL,
    strengths                  VARCHAR(2000)  NULL,
    weaknesses                 VARCHAR(2000)  NULL,

    -- Điểm tổ trưởng đánh giá
    reviewer_score_a           DECIMAL(5, 2)  NULL,
    reviewer_score_b           DECIMAL(5, 2)  NULL,
    reviewer_score_c_plus      DECIMAL(5, 2)  NULL,
    reviewer_score_c_minus     DECIMAL(5, 2)  NULL,
    reviewer_total_score       DECIMAL(5, 2)  NULL,
    reviewer_classification    VARCHAR(100)   NULL,
    reviewer_notes             VARCHAR(2000)  NULL,
    reviewer_id                BIGINT         NULL,
    reviewer_name_snapshot     VARCHAR(400)   NULL,

    -- Điểm Ban Giám Hiệu (Hội đồng thi đua, khen thưởng)
    bgh_score_a                DECIMAL(5, 2)  NULL,
    bgh_score_b                DECIMAL(5, 2)  NULL,
    bgh_score_c_plus           DECIMAL(5, 2)  NULL,
    bgh_score_c_minus          DECIMAL(5, 2)  NULL,
    bgh_total_score            DECIMAL(5, 2)  NULL,
    bgh_classification         VARCHAR(100)   NULL,
    bgh_notes                  VARCHAR(2000)  NULL,
    bgh_reviewer_id            BIGINT         NULL,
    bgh_reviewer_name_snapshot VARCHAR(400)   NULL,
    bgh_reviewed_at            TIMESTAMP      NULL,

    criteria_data_json         TEXT           NULL,

    exported_file_name         VARCHAR(500)   NULL,
    exported_file_path         VARCHAR(500)   NULL,
    exported_file_size         BIGINT         NULL,
    exported_file_type         VARCHAR(100)   NULL,
    exported_at                TIMESTAMP      NULL,
    exported_file_data         BYTEA          NULL,

    submitted_at               TIMESTAMP      NULL,
    reviewed_at                TIMESTAMP      NULL,
    created_at                 TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                 TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_nq52_user_period UNIQUE (user_id, evaluation_month, evaluation_year),
    CONSTRAINT fk_nq52_user         FOREIGN KEY (user_id)         REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_nq52_department   FOREIGN KEY (department_id)   REFERENCES departments(id),
    CONSTRAINT fk_nq52_reviewer     FOREIGN KEY (reviewer_id)     REFERENCES users(id) ON DELETE NO ACTION,
    CONSTRAINT fk_nq52_bgh_reviewer FOREIGN KEY (bgh_reviewer_id) REFERENCES users(id) ON DELETE NO ACTION
);

CREATE INDEX ix_nq52_user        ON nq52_evaluations(user_id);
CREATE INDEX ix_nq52_dept_status ON nq52_evaluations(department_id, status);
CREATE INDEX ix_nq52_period      ON nq52_evaluations(evaluation_year, evaluation_month);

-- 2. Bảng thống kê, tự đánh giá kết quả thực hiện nhiệm vụ (Mẫu 01TKNV)
CREATE TABLE nq52_work_results (
    id                          BIGSERIAL PRIMARY KEY,
    user_id                     BIGINT        NOT NULL,
    department_id               BIGINT        NOT NULL,
    evaluation_month            INT           NOT NULL,
    evaluation_year             INT           NOT NULL,
    status                      VARCHAR(30)   NOT NULL DEFAULT 'DRAFT',

    teacher_name_snapshot       VARCHAR(400)  NOT NULL,
    position_title              VARCHAR(200)  NOT NULL DEFAULT 'Giáo viên',
    work_unit                   VARCHAR(300)  NOT NULL DEFAULT 'Trường THCS Nguyễn Văn Linh',
    department_name_snapshot    VARCHAR(200)  NOT NULL,
    campus_name_snapshot        VARCHAR(200)  NULL,
    evaluation_date_str         VARCHAR(100)  NULL,

    total_assigned              INT           NOT NULL DEFAULT 0,
    total_completed             INT           NOT NULL DEFAULT 0,
    total_uncompleted           INT           NOT NULL DEFAULT 0,
    completion_rate             DECIMAL(5, 2) NOT NULL DEFAULT 0.00,

    progress_early              INT           NOT NULL DEFAULT 0,
    progress_on_time            INT           NOT NULL DEFAULT 0,
    progress_late               INT           NOT NULL DEFAULT 0,
    on_time_rate                DECIMAL(5, 2) NOT NULL DEFAULT 0.00,

    quality_standard            INT           NOT NULL DEFAULT 0,
    quality_exceeded            INT           NOT NULL DEFAULT 0,
    quality_substandard         INT           NOT NULL DEFAULT 0,
    quality_rate                DECIMAL(5, 2) NOT NULL DEFAULT 0.00,

    summary_notes               VARCHAR(2000) NULL,
    tasks_data_json             TEXT          NULL,

    reviewer_id                 BIGINT        NULL,
    reviewer_name_snapshot      VARCHAR(400)  NULL,
    reviewer_notes              VARCHAR(2000) NULL,

    bgh_reviewer_id             BIGINT        NULL,
    bgh_reviewer_name_snapshot  VARCHAR(400)  NULL,
    bgh_notes                   VARCHAR(2000) NULL,
    bgh_reviewed_at             TIMESTAMP     NULL,

    submitted_at                TIMESTAMP     NULL,
    reviewed_at                 TIMESTAMP     NULL,

    exported_file_name          VARCHAR(500)  NULL,
    exported_file_path          VARCHAR(500)  NULL,
    exported_file_size          BIGINT        NULL,
    exported_file_type          VARCHAR(100)  NULL,
    exported_at                 TIMESTAMP     NULL,
    exported_file_data          BYTEA         NULL,

    created_at                  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_nq52_wr_user_period  UNIQUE (user_id, evaluation_month, evaluation_year),
    CONSTRAINT fk_nq52_wr_user         FOREIGN KEY (user_id)         REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_nq52_wr_department   FOREIGN KEY (department_id)   REFERENCES departments(id),
    CONSTRAINT fk_nq52_wr_reviewer     FOREIGN KEY (reviewer_id)     REFERENCES users(id) ON DELETE NO ACTION,
    CONSTRAINT fk_nq52_wr_bgh_reviewer FOREIGN KEY (bgh_reviewer_id) REFERENCES users(id) ON DELETE NO ACTION
);

CREATE INDEX ix_nq52_wr_user        ON nq52_work_results(user_id);
CREATE INDEX ix_nq52_wr_dept_status ON nq52_work_results(department_id, status);
CREATE INDEX ix_nq52_wr_period      ON nq52_work_results(evaluation_year, evaluation_month);

-- 3. Bản ghi Chữ ký số điện tử NQ52
CREATE TABLE nq52_digital_signatures (
    id                      BIGSERIAL PRIMARY KEY,
    document_type           VARCHAR(50)  NOT NULL,
    document_id             BIGINT       NOT NULL,
    signing_role            VARCHAR(50)  NOT NULL,
    signer_id               BIGINT       NOT NULL,
    signer_name_snapshot    VARCHAR(255) NOT NULL,
    signer_position         VARCHAR(100) NOT NULL,
    work_unit               VARCHAR(300) NOT NULL DEFAULT 'Trường THCS Nguyễn Văn Linh',
    signature_type          VARCHAR(50)  NOT NULL,
    ca_provider             VARCHAR(100) NOT NULL,

    cert_subject            VARCHAR(500) NULL,
    cert_serial             VARCHAR(100) NULL,
    cert_issuer             VARCHAR(500) NULL,
    cert_valid_from         TIMESTAMP    NULL,
    cert_valid_to           TIMESTAMP    NULL,

    data_hash_sha256        VARCHAR(128) NOT NULL,
    signature_value         TEXT         NOT NULL,
    timestamp_token         TEXT         NULL,
    signed_at               TIMESTAMP    NOT NULL,
    signature_image_base64  TEXT         NULL,

    transaction_id          VARCHAR(100) NULL,
    ip_address              VARCHAR(50)  NULL,
    user_agent              VARCHAR(500) NULL,
    status                  VARCHAR(30)  NOT NULL DEFAULT 'VALID',
    revocation_reason       VARCHAR(500) NULL,
    revoked_at              TIMESTAMP    NULL,
    created_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_nq52_sig_user FOREIGN KEY (signer_id) REFERENCES users(id) ON DELETE NO ACTION
);

CREATE INDEX idx_nq52_sig_doc    ON nq52_digital_signatures(document_type, document_id);
CREATE INDEX idx_nq52_sig_signer ON nq52_digital_signatures(signer_id);
CREATE INDEX idx_nq52_sig_status ON nq52_digital_signatures(status);

-- 4. Hồ sơ & Con dấu Chữ ký số cá nhân
CREATE TABLE nq52_user_signature_profiles (
    id                      BIGSERIAL PRIMARY KEY,
    user_id                 BIGINT       NOT NULL UNIQUE,

    moet_id                 VARCHAR(50)  NULL,
    full_name               VARCHAR(255) NULL,
    dob                     VARCHAR(50)  NULL,
    gender                  VARCHAR(20)  DEFAULT 'Nam',
    national_id             VARCHAR(50)  NULL,
    personal_id             VARCHAR(50)  NULL,

    registration_status     VARCHAR(100) DEFAULT 'Đã duyệt tài khoản',
    signature_type          VARCHAR(100) DEFAULT 'REMOTE SIGNING',
    ca_provider             VARCHAR(255) DEFAULT 'Tập đoàn Bưu chính Viễn thông Việt Nam (VNPT-CA)',
    ca_username             VARCHAR(255) NULL,
    ca_password             VARCHAR(255) NULL,
    last_ca_response        TEXT         NULL,
    linked_at               TIMESTAMP    NULL,

    cert_serial             VARCHAR(100) NULL,
    cert_subject            VARCHAR(500) NULL,
    valid_from              VARCHAR(50)  NULL,
    valid_to                VARCHAR(50)  NULL,
    owner_info              VARCHAR(500) NULL,

    signature_image_base64  TEXT         NULL,
    auto_attach_signature   BOOLEAN      DEFAULT TRUE,

    created_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_nq52_profile_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_nq52_profile_user ON nq52_user_signature_profiles(user_id);
