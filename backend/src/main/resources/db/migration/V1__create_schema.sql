CREATE TABLE app_users (
    id            UUID PRIMARY KEY,
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    display_name  VARCHAR(80)  NOT NULL,
    sample_data   BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_app_users_email UNIQUE (email)
);

CREATE TABLE todos (
    id              UUID PRIMARY KEY,
    owner_id        UUID         NOT NULL REFERENCES app_users (id) ON DELETE CASCADE,
    entry_date      DATE         NOT NULL,
    title           VARCHAR(500) NOT NULL,
    done            BOOLEAN      NOT NULL DEFAULT FALSE,
    reminder_time   TIME,
    reminder_repeat VARCHAR(16),
    alert_date      DATE,
    alert_time      TIME,
    alert_lead      VARCHAR(8),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_todos_owner_entry ON todos (owner_id, entry_date);
CREATE INDEX idx_todos_owner_alert ON todos (owner_id, alert_date);

CREATE TABLE activities (
    id            UUID PRIMARY KEY,
    owner_id      UUID         NOT NULL REFERENCES app_users (id) ON DELETE CASCADE,
    entry_date    DATE         NOT NULL,
    activity_time TIME         NOT NULL,
    description   VARCHAR(500) NOT NULL,
    category      VARCHAR(40)  NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_activities_owner_entry ON activities (owner_id, entry_date);

CREATE TABLE memories (
    id         UUID PRIMARY KEY,
    owner_id   UUID          NOT NULL REFERENCES app_users (id) ON DELETE CASCADE,
    entry_date DATE          NOT NULL,
    body       VARCHAR(4000) NOT NULL,
    mood       VARCHAR(40)   NOT NULL,
    pinned     BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_memories_owner_entry ON memories (owner_id, entry_date);

CREATE TABLE contacts (
    id          UUID PRIMARY KEY,
    owner_id    UUID          NOT NULL REFERENCES app_users (id) ON DELETE CASCADE,
    linked_date DATE          NOT NULL,
    name        VARCHAR(120)  NOT NULL,
    company     VARCHAR(120),
    job_title   VARCHAR(120),
    tags        VARCHAR(200),
    purpose     VARCHAR(200)  NOT NULL,
    how_met     VARCHAR(40),
    referred_by VARCHAR(120),
    follow_up   DATE,
    phone       VARCHAR(30),
    email       VARCHAR(254),
    address     VARCHAR(500),
    notes       VARCHAR(4000),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_contacts_owner_linked ON contacts (owner_id, linked_date);
