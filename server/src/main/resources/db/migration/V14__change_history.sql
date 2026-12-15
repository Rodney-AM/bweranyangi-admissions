-- Change history: every saved change to an application (and to the admission settings), with who made it,
-- when, and each field's value before and after. Rows are only ever added.
CREATE TABLE application_history (
    id       BIGSERIAL     PRIMARY KEY,
    subject  VARCHAR(64)   NOT NULL,
    changed_at VARCHAR(40) NOT NULL,
    by_who   VARCHAR(160)  NOT NULL,
    summary  VARCHAR(300)  NOT NULL,
    changes  TEXT          NOT NULL
);
CREATE INDEX application_history_subject ON application_history (subject, id);
