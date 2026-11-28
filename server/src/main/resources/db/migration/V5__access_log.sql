-- Pages / sections opened by signed-in users (shown in the Access log)
CREATE TABLE access_log (
    id         VARCHAR(64)  PRIMARY KEY,
    user_id    VARCHAR(64)  NOT NULL,
    username   VARCHAR(80)  NOT NULL,
    full_name  VARCHAR(200),
    role       VARCHAR(20),
    area       VARCHAR(30)  NOT NULL,
    allowed    BOOLEAN      NOT NULL,
    ip         VARCHAR(64),
    device     VARCHAR(200),
    at         VARCHAR(40)  NOT NULL
);
CREATE INDEX idx_access_at ON access_log (at);
