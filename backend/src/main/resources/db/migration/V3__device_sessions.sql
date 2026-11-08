-- Sign-ins from the phone apps, which use tokens instead of cookies. Only SHA-256 hashes of the
-- tokens are stored. previous_refresh_hash detects a refresh token being used twice (a sign it
-- was copied), which revokes the whole sign-in.
CREATE TABLE device_sessions (
    id                    UUID PRIMARY KEY,
    user_id               UUID        NOT NULL REFERENCES app_users (id) ON DELETE CASCADE,
    device_name           VARCHAR(80),
    access_hash           VARCHAR(64) NOT NULL,
    access_expires_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    refresh_hash          VARCHAR(64) NOT NULL,
    previous_refresh_hash VARCHAR(64),
    refresh_expires_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    last_used_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_device_sessions_access UNIQUE (access_hash),
    CONSTRAINT uk_device_sessions_refresh UNIQUE (refresh_hash)
);
CREATE INDEX idx_device_sessions_previous ON device_sessions (previous_refresh_hash);
CREATE INDEX idx_device_sessions_user ON device_sessions (user_id);
