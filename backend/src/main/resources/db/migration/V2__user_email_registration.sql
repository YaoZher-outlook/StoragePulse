ALTER TABLE sys_user
  ADD COLUMN email VARCHAR(254) NULL AFTER username,
  ADD COLUMN email_verified_at DATETIME(3) NULL AFTER enabled,
  ADD UNIQUE KEY uk_sys_user_email (email);

