-- Fast look-ups for the sign-in guessing protection (recent attempts per username and per address).
-- Numbered 9 so it fits after the full platform's V6–V8 as well as the admissions edition's V5.
CREATE INDEX idx_signin_username_at ON signin_log (username, at);
CREATE INDEX idx_signin_ip_at ON signin_log (ip, at);
