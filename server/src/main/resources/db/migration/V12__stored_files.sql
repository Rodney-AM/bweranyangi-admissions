-- Copies of uploaded files (result slips, website photos and documents), kept in the database
-- for hosting without a permanent disk (e.g. Render's free plan, BWERAS_FILES_IN_DB=true).
-- On start-up the server writes any missing files back to its data folder.
CREATE TABLE stored_files (
    path        VARCHAR(400) PRIMARY KEY,
    bytes       BYTEA        NOT NULL,
    updated_at  VARCHAR(40)  NOT NULL
);
