import { MigrationInterface, QueryRunner } from 'typeorm';

export class InitSchema1700000000000 implements MigrationInterface {
  name = 'InitSchema1700000000000';

  public async up(queryRunner: QueryRunner): Promise<void> {
    await queryRunner.query(`
      CREATE TABLE IF NOT EXISTS campuses (
        id          BIGSERIAL PRIMARY KEY,
        name        VARCHAR(200) NOT NULL,
        is_default  BOOLEAN      NOT NULL DEFAULT FALSE,
        CONSTRAINT uq_campuses_name UNIQUE (name)
      );

      CREATE TABLE IF NOT EXISTS departments (
        id   BIGSERIAL PRIMARY KEY,
        name VARCHAR(200) NOT NULL,
        CONSTRAINT uq_departments_name UNIQUE (name)
      );

      CREATE TABLE IF NOT EXISTS users (
        id                  BIGSERIAL PRIMARY KEY,
        last_name           VARCHAR(100)  NOT NULL,
        given_name          VARCHAR(200)  NOT NULL,
        email               VARCHAR(320)  NOT NULL,
        password_hash       VARCHAR(500)  NOT NULL,
        department_id       BIGINT        NULL,
        campus_id           BIGINT        NULL,
        status              VARCHAR(30)   NOT NULL DEFAULT 'PENDING_EMAIL',
        lock_reason         VARCHAR(1000) NULL,
        locked_at           TIMESTAMP     NULL,
        token_version       INT           NOT NULL DEFAULT 0,
        failed_login_count  INT           NOT NULL DEFAULT 0,
        locked_until        TIMESTAMP     NULL,
        created_at          TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
        updated_at          TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
        CONSTRAINT uq_users_email UNIQUE (email),
        CONSTRAINT fk_users_department FOREIGN KEY (department_id) REFERENCES departments(id),
        CONSTRAINT fk_users_campus     FOREIGN KEY (campus_id)     REFERENCES campuses(id)
      );

      CREATE INDEX IF NOT EXISTS ix_users_email  ON users(email);
      CREATE INDEX IF NOT EXISTS ix_users_status ON users(status);

      CREATE TABLE IF NOT EXISTS roles (
        id   BIGSERIAL PRIMARY KEY,
        code VARCHAR(50)  NOT NULL,
        name VARCHAR(200) NOT NULL,
        CONSTRAINT uq_roles_code UNIQUE (code)
      );

      CREATE TABLE IF NOT EXISTS permissions (
        id   BIGSERIAL PRIMARY KEY,
        code VARCHAR(100) NOT NULL,
        CONSTRAINT uq_permissions_code UNIQUE (code)
      );

      CREATE TABLE IF NOT EXISTS role_permissions (
        role_id       BIGINT NOT NULL,
        permission_id BIGINT NOT NULL,
        CONSTRAINT pk_role_permissions PRIMARY KEY (role_id, permission_id),
        CONSTRAINT fk_rp_role       FOREIGN KEY (role_id)       REFERENCES roles(id)       ON DELETE CASCADE,
        CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id) REFERENCES permissions(id) ON DELETE CASCADE
      );

      CREATE TABLE IF NOT EXISTS user_roles (
        user_id BIGINT NOT NULL,
        role_id BIGINT NOT NULL,
        CONSTRAINT pk_user_roles PRIMARY KEY (user_id, role_id),
        CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
        CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE
      );

      CREATE TABLE IF NOT EXISTS email_verification_codes (
        id           BIGSERIAL PRIMARY KEY,
        user_id      BIGINT       NOT NULL,
        code_hash    VARCHAR(500) NOT NULL,
        expires_at   TIMESTAMP    NOT NULL,
        attempts     INT          NOT NULL DEFAULT 0,
        last_sent_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
        consumed_at  TIMESTAMP    NULL,
        created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
        CONSTRAINT fk_evc_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
      );

      CREATE TABLE IF NOT EXISTS password_reset_tokens (
        id          BIGSERIAL PRIMARY KEY,
        user_id     BIGINT       NOT NULL,
        code_hash   VARCHAR(500) NOT NULL,
        expires_at  TIMESTAMP    NOT NULL,
        attempts    INT          NOT NULL DEFAULT 0,
        consumed_at TIMESTAMP    NULL,
        created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
        CONSTRAINT fk_prt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
      );

      CREATE TABLE IF NOT EXISTS refresh_tokens (
        id              BIGSERIAL PRIMARY KEY,
        user_id         BIGINT       NOT NULL,
        token_hash      VARCHAR(500) NOT NULL,
        family_id       VARCHAR(100) NOT NULL,
        expires_at      TIMESTAMP    NOT NULL,
        revoked_at      TIMESTAMP    NULL,
        replaced_by_id  BIGINT       NULL,
        ip              VARCHAR(50)  NULL,
        user_agent      VARCHAR(500) NULL,
        created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
        CONSTRAINT uq_refresh_token_hash UNIQUE (token_hash),
        CONSTRAINT fk_rt_user     FOREIGN KEY (user_id)        REFERENCES users(id) ON DELETE CASCADE,
        CONSTRAINT fk_rt_replaced FOREIGN KEY (replaced_by_id) REFERENCES refresh_tokens(id)
      );

      CREATE INDEX IF NOT EXISTS ix_refresh_tokens_family ON refresh_tokens(family_id);

      CREATE TABLE IF NOT EXISTS notifications (
        id         BIGSERIAL PRIMARY KEY,
        user_id    BIGINT       NOT NULL,
        type       VARCHAR(50)  NOT NULL,
        title      VARCHAR(500) NOT NULL,
        link       VARCHAR(500) NULL,
        read_at    TIMESTAMP    NULL,
        created_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
        CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
      );

      CREATE TABLE IF NOT EXISTS email_outbox (
        id              BIGSERIAL PRIMARY KEY,
        to_email        VARCHAR(320)  NOT NULL,
        subject         VARCHAR(500)  NOT NULL,
        template        VARCHAR(200)  NOT NULL,
        payload_json    TEXT          NULL,
        status          VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
        attempts        INT           NOT NULL DEFAULT 0,
        next_attempt_at TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
        last_error      VARCHAR(2000) NULL,
        created_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
        sent_at         TIMESTAMP     NULL
      );

      CREATE INDEX IF NOT EXISTS ix_email_outbox_status ON email_outbox(status, next_attempt_at);

      CREATE TABLE IF NOT EXISTS audit_logs (
        id                   BIGSERIAL PRIMARY KEY,
        actor_user_id        BIGINT       NULL,
        actor_email_snapshot VARCHAR(320) NULL,
        action               VARCHAR(100) NOT NULL,
        target_type          VARCHAR(100) NULL,
        target_id            BIGINT       NULL,
        ip                   VARCHAR(50)  NULL,
        detail               TEXT         NULL,
        created_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
      );

      CREATE TABLE IF NOT EXISTS pending_registrations (
        id            BIGSERIAL PRIMARY KEY,
        email         VARCHAR(150) NOT NULL UNIQUE,
        last_name     VARCHAR(50)  NOT NULL,
        given_name    VARCHAR(80)  NOT NULL,
        password_hash VARCHAR(255) NOT NULL,
        department_id BIGINT       NOT NULL,
        campus_id     BIGINT       NOT NULL,
        code_hash     VARCHAR(500) NOT NULL,
        expires_at    TIMESTAMP    NOT NULL,
        attempts      INT          NOT NULL DEFAULT 0,
        last_sent_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
        created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
      );

      CREATE TABLE IF NOT EXISTS nq52_evaluations (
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
        self_score_a               DECIMAL(5, 2)  NOT NULL DEFAULT 0.00,
        self_score_b               DECIMAL(5, 2)  NOT NULL DEFAULT 0.00,
        self_score_c_plus          DECIMAL(5, 2)  NOT NULL DEFAULT 0.00,
        self_score_c_minus         DECIMAL(5, 2)  NOT NULL DEFAULT 0.00,
        self_total_score           DECIMAL(5, 2)  NOT NULL DEFAULT 0.00,
        self_classification        VARCHAR(100)   NULL,
        strengths                  VARCHAR(2000)  NULL,
        weaknesses                 VARCHAR(2000)  NULL,
        reviewer_score_a           DECIMAL(5, 2)  NULL,
        reviewer_score_b           DECIMAL(5, 2)  NULL,
        reviewer_score_c_plus      DECIMAL(5, 2)  NULL,
        reviewer_score_c_minus     DECIMAL(5, 2)  NULL,
        reviewer_total_score       DECIMAL(5, 2)  NULL,
        reviewer_classification    VARCHAR(100)   NULL,
        reviewer_notes             VARCHAR(2000)  NULL,
        reviewer_id                BIGINT         NULL,
        reviewer_name_snapshot     VARCHAR(400)   NULL,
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

      CREATE INDEX IF NOT EXISTS ix_nq52_user        ON nq52_evaluations(user_id);
      CREATE INDEX IF NOT EXISTS ix_nq52_dept_status ON nq52_evaluations(department_id, status);
      CREATE INDEX IF NOT EXISTS ix_nq52_period      ON nq52_evaluations(evaluation_year, evaluation_month);

      CREATE TABLE IF NOT EXISTS nq52_work_results (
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

      CREATE INDEX IF NOT EXISTS ix_nq52_wr_user        ON nq52_work_results(user_id);
      CREATE INDEX IF NOT EXISTS ix_nq52_wr_dept_status ON nq52_work_results(department_id, status);
      CREATE INDEX IF NOT EXISTS ix_nq52_wr_period      ON nq52_work_results(evaluation_year, evaluation_month);

      CREATE TABLE IF NOT EXISTS nq52_digital_signatures (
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

      CREATE INDEX IF NOT EXISTS idx_nq52_sig_doc    ON nq52_digital_signatures(document_type, document_id);
      CREATE INDEX IF NOT EXISTS idx_nq52_sig_signer ON nq52_digital_signatures(signer_id);
      CREATE INDEX IF NOT EXISTS idx_nq52_sig_status ON nq52_digital_signatures(status);

      CREATE TABLE IF NOT EXISTS nq52_user_signature_profiles (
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

      CREATE INDEX IF NOT EXISTS idx_nq52_profile_user ON nq52_user_signature_profiles(user_id);
    `);
  }

  public async down(queryRunner: QueryRunner): Promise<void> {
    await queryRunner.query(`
      DROP TABLE IF EXISTS nq52_user_signature_profiles;
      DROP TABLE IF EXISTS nq52_digital_signatures;
      DROP TABLE IF EXISTS nq52_work_results;
      DROP TABLE IF EXISTS nq52_evaluations;
      DROP TABLE IF EXISTS pending_registrations;
      DROP TABLE IF EXISTS audit_logs;
      DROP TABLE IF EXISTS email_outbox;
      DROP TABLE IF EXISTS notifications;
      DROP TABLE IF EXISTS refresh_tokens;
      DROP TABLE IF EXISTS password_reset_tokens;
      DROP TABLE IF EXISTS email_verification_codes;
      DROP TABLE IF EXISTS user_roles;
      DROP TABLE IF EXISTS role_permissions;
      DROP TABLE IF EXISTS permissions;
      DROP TABLE IF EXISTS roles;
      DROP TABLE IF EXISTS users;
      DROP TABLE IF EXISTS departments;
      DROP TABLE IF EXISTS campuses;
    `);
  }
}

