CREATE TABLE documents (
    id            UUID PRIMARY KEY,
    owner_id      UUID          NOT NULL REFERENCES app_users (id) ON DELETE CASCADE,
    title         VARCHAR(160)  NOT NULL,
    format        VARCHAR(8)    NOT NULL,
    size_bytes    BIGINT        NOT NULL,
    page_count    INT           NOT NULL,
    sha256        VARCHAR(64)   NOT NULL,
    has_thumbnail BOOLEAN       NOT NULL DEFAULT FALSE,
    linked_date   DATE,
    notes         VARCHAR(2000),
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_documents_owner_linked ON documents (owner_id, linked_date);

-- Share links. Only a SHA-256 hash of each link's secret token is stored.
CREATE TABLE document_shares (
    id          UUID PRIMARY KEY,
    document_id UUID        NOT NULL REFERENCES documents (id) ON DELETE CASCADE,
    owner_id    UUID        NOT NULL REFERENCES app_users (id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_document_shares_token UNIQUE (token_hash)
);
CREATE INDEX idx_document_shares_document ON document_shares (document_id);
