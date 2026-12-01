-- ============================================================
-- V1__init_base.sql — Schema cơ sở cho hệ thống NVL_DocEval (PostgreSQL)
-- ============================================================

CREATE TABLE campuses (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(200) NOT NULL,
    is_default  BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT uq_campuses_name UNIQUE (name)
);

CREATE TABLE departments (
    id   BIGSERIAL PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    CONSTRAINT uq_departments_name UNIQUE (name)
);

CREATE TABLE users (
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

CREATE INDEX ix_users_email  ON users(email);
CREATE INDEX ix_users_status ON users(status);

CREATE TABLE roles (
    id   BIGSERIAL PRIMARY KEY,
    code VARCHAR(50)  NOT NULL,
    name VARCHAR(200) NOT NULL,
    CONSTRAINT uq_roles_code UNIQUE (code)
);

CREATE TABLE permissions (
    id   BIGSERIAL PRIMARY KEY,
    code VARCHAR(100) NOT NULL,
    CONSTRAINT uq_permissions_code UNIQUE (code)
);

CREATE TABLE role_permissions (
    role_id       BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    CONSTRAINT pk_role_permissions PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_rp_role       FOREIGN KEY (role_id)       REFERENCES roles(id)       ON DELETE CASCADE,
    CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id) REFERENCES permissions(id) ON DELETE CASCADE
);

CREATE TABLE user_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    CONSTRAINT pk_user_roles PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE CASCADE
);

CREATE TABLE email_verification_codes (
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

CREATE TABLE password_reset_tokens (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    code_hash   VARCHAR(500) NOT NULL,
    expires_at  TIMESTAMP    NOT NULL,
    attempts    INT          NOT NULL DEFAULT 0,
    consumed_at TIMESTAMP    NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_prt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE refresh_tokens (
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

CREATE INDEX ix_refresh_tokens_family ON refresh_tokens(family_id);

CREATE TABLE notifications (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT       NOT NULL,
    type       VARCHAR(50)  NOT NULL,
    title      VARCHAR(500) NOT NULL,
    link       VARCHAR(500) NULL,
    read_at    TIMESTAMP    NULL,
    created_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE email_outbox (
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

CREATE INDEX ix_email_outbox_status ON email_outbox(status, next_attempt_at);

CREATE TABLE audit_logs (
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
