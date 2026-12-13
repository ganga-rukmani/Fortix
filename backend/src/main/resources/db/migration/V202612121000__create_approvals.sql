CREATE TABLE document_approvals (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id UUID NOT NULL REFERENCES documents(id),
    event       VARCHAR(20) NOT NULL CHECK (event IN ('SUBMITTED','APPROVED','REJECTED')),
    actor       UUID NOT NULL REFERENCES users(id),
    comment     TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
