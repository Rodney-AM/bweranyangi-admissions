-- Sign-in log (successful and failed sign-ins), shown to the Director of Studies in Accounts
CREATE TABLE signin_log (
    id         VARCHAR(64)  PRIMARY KEY,
    user_id    VARCHAR(64),
    username   VARCHAR(80)  NOT NULL,
    full_name  VARCHAR(200),
    role       VARCHAR(20),
    success    BOOLEAN      NOT NULL,
    reason     VARCHAR(120),
    ip         VARCHAR(64),
    device     VARCHAR(200),
    at         VARCHAR(40)  NOT NULL
);
CREATE INDEX idx_signin_at ON signin_log (at);
