CREATE TABLE integrity_ledger (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id   UUID NOT NULL,
    file_hash     CHAR(64) NOT NULL,
    previous_hash CHAR(64) NOT NULL,
    block_hash    CHAR(64) NOT NULL
);

CREATE FUNCTION block_ledger_change() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'integrity_ledger is append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER ledger_append_only
    BEFORE UPDATE OR DELETE ON integrity_ledger
    FOR EACH ROW EXECUTE FUNCTION block_ledger_change();


