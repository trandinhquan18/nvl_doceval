CREATE TABLE pending_registrations (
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
