-- Two-step sign-in for the Director of Studies: the authenticator app's key and the one-time recovery codes
-- (kept as fingerprints, like sign-in keys). NULL = not set up yet.
ALTER TABLE users ADD COLUMN totp_secret VARCHAR(64);
ALTER TABLE users ADD COLUMN recovery_codes TEXT;
