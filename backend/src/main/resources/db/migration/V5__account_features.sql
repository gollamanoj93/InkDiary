-- Email verification and one-time links (password reset, address verification).
ALTER TABLE app_users ADD COLUMN email_verified_at TIMESTAMP WITH TIME ZONE;

-- Only a SHA-256 hash of each link's secret is stored. Links are single-use and expire.
CREATE TABLE account_tokens (
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES app_users (id) ON DELETE CASCADE,
    purpose    VARCHAR(16) NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_account_tokens_hash UNIQUE (token_hash)
);
CREATE INDEX idx_account_tokens_user ON account_tokens (user_id, purpose);
