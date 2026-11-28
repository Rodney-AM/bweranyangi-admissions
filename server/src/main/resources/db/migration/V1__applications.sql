-- Admissions applications for every class (S.1–S.6).
-- Queryable columns are kept flat; the full application is stored as JSON in `payload`
-- so the shared Kotlin model can evolve without a migration for every new field.
CREATE TABLE applications (
    id               VARCHAR(64)  PRIMARY KEY,
    entry_class      VARCHAR(8)   NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    fee_status       VARCHAR(20)  NOT NULL,  -- commitment fee after admission: None, Awaiting, Received
    full_name        VARCHAR(200) NOT NULL,
    district         VARCHAR(100) NOT NULL,
    score            INTEGER,
    admission_number VARCHAR(60),
    payload          TEXT         NOT NULL,
    created_at       VARCHAR(40)  NOT NULL,
    updated_at       VARCHAR(40)  NOT NULL
);

CREATE INDEX idx_applications_class_status ON applications (entry_class, status);
CREATE INDEX idx_applications_score ON applications (score);
