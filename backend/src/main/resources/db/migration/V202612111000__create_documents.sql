CREATE TABLE departments (
    id   SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE categories (
    id   SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE documents (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    document_code      VARCHAR(40)  NOT NULL UNIQUE,
    title              VARCHAR(255) NOT NULL,
    description        TEXT,
    category_id        SMALLINT NOT NULL REFERENCES categories(id),
    department_id      SMALLINT NOT NULL REFERENCES departments(id),
    uploaded_by        UUID NOT NULL REFERENCES users(id),
    document_date      DATE,
    sensitivity_level  VARCHAR(20) NOT NULL
        CHECK (sensitivity_level IN ('PUBLIC','INTERNAL','CONFIDENTIAL','RESTRICTED')),
    case_reference     VARCHAR(100),
    current_version_id UUID,
    status             VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    archived_at        TIMESTAMPTZ
);

CREATE TABLE document_versions (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id        UUID NOT NULL REFERENCES documents(id),
    version_number     INT NOT NULL,
    storage_object_key VARCHAR(255) NOT NULL UNIQUE,
    original_filename  VARCHAR(255) NOT NULL,
    file_type          VARCHAR(100) NOT NULL,
    file_size          BIGINT NOT NULL,
    sha256_hash        CHAR(64) NOT NULL,
    encrypted_key      BYTEA NOT NULL,
    key_iv             BYTEA NOT NULL,
    file_iv            BYTEA NOT NULL,
    uploaded_by        UUID NOT NULL REFERENCES users(id),
    uploaded_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    revision_description TEXT,
    UNIQUE (document_id, version_number)
);

ALTER TABLE documents ADD FOREIGN KEY (current_version_id)
    REFERENCES document_versions(id);

INSERT INTO departments (name) VALUES ('Police'), ('Legal'), ('Forensics');

INSERT INTO categories (name) VALUES
    ('FIR'), ('Police Reports'), ('Witness Statements'), ('Charge Sheets'),
    ('Court Orders'), ('Legal Notices'), ('Forensic Reports'),
    ('Evidence Records'), ('Other Documents');