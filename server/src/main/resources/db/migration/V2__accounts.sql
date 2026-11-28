-- Staff accounts and sign-in sessions.
-- Same table shape as the full Bweras platform, so e-learning and library can be added later.
CREATE TABLE users (
    id                   VARCHAR(64)  PRIMARY KEY,
    username             VARCHAR(80)  NOT NULL UNIQUE,
    password_hash        VARCHAR(255) NOT NULL,
    role                 VARCHAR(20)  NOT NULL,
    full_name            VARCHAR(200) NOT NULL,
    class_label          VARCHAR(8),
    active               BOOLEAN      NOT NULL,
    must_change_password BOOLEAN      NOT NULL,
    payload              TEXT         NOT NULL,
    created_at           VARCHAR(40)  NOT NULL
);

CREATE TABLE sessions (
    token      VARCHAR(100) PRIMARY KEY,
    user_id    VARCHAR(64)  NOT NULL,
    expires_at BIGINT       NOT NULL
);
CREATE INDEX idx_sessions_user ON sessions (user_id);
