-- Raising a user's session version signs them out everywhere.
ALTER TABLE users
    ADD COLUMN session_version INTEGER NOT NULL DEFAULT 0;

-- One row per user, reused for each new code. Only a hash of the code is stored.
CREATE TABLE password_reset_codes (
    user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    code_hash VARCHAR(100),
    failed_attempts INTEGER NOT NULL,
    issued_at TIMESTAMP WITH TIME ZONE NOT NULL,
    window_started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    codes_in_window INTEGER NOT NULL
);
