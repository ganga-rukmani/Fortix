CREATE TABLE document_shares (
    document_id UUID NOT NULL REFERENCES documents(id),
    shared_with UUID NOT NULL REFERENCES users(id),
    shared_by   UUID NOT NULL REFERENCES users(id),
    expires_at  TIMESTAMPTZ,
    PRIMARY KEY (document_id, shared_with)
);
