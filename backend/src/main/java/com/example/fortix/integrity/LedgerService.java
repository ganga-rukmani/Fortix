package com.example.fortix.integrity;

import com.example.fortix.audit.AuditService;
import com.example.fortix.storage.EncryptionService;
import io.minio.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class LedgerService {
    private final JdbcClient db;
    private final MinioClient minio;
    private final EncryptionService encryption;
    private final AuditService audit;
    private final String bucket;

    public LedgerService(JdbcClient db, MinioClient minio, EncryptionService encryption,
                         AuditService audit, @Value("${app.minio.bucket}") String bucket) {
        this.db = db;
        this.minio = minio;
        this.encryption = encryption;
        this.audit = audit;
        this.bucket = bucket;
    }

    @Transactional
    public void record(UUID documentId, String fileHash) {
        // one writer at a time, so the chain cannot fork
        db.sql("SELECT pg_advisory_xact_lock(1)").query().listOfRows();
        String previous = db.sql("SELECT block_hash FROM integrity_ledger ORDER BY id DESC LIMIT 1")
            .query(String.class).optional().orElse("0".repeat(64));
        db.sql("""
                INSERT INTO integrity_ledger (document_id, file_hash, previous_hash, block_hash)
                VALUES (?, ?, ?, ?)""")
            .params(documentId, fileHash, previous, blockHash(previous, documentId, fileHash))
            .update();
    }

    @PostMapping("/api/integrity/{documentId}")
    public Map<String, String> verify(@PathVariable UUID documentId, Authentication auth) throws Exception {
        var rows = db.sql("""
                SELECT v.storage_object_key, v.encrypted_key, v.key_iv, v.file_iv
                FROM documents d JOIN document_versions v ON v.id = d.current_version_id
                WHERE d.id = ?""")
            .param(documentId).query().listOfRows();
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var row = rows.get(0);

        var recorded = db.sql("""
                SELECT file_hash FROM integrity_ledger
                WHERE document_id = ? ORDER BY id DESC LIMIT 1""")
            .param(documentId).query(String.class).optional();

        String result;
        if (!chainIsValid()) {
            result = "LEDGER_BROKEN";
        } else if (recorded.isEmpty()) {
            result = "NOT_RECORDED";
        } else {
            try (var in = minio.getObject(GetObjectArgs.builder().bucket(bucket)
                    .object((String) row.get("storage_object_key")).build())) {
                byte[] plain = encryption.decrypt(in.readAllBytes(), (byte[]) row.get("encrypted_key"),
                        (byte[]) row.get("key_iv"), (byte[]) row.get("file_iv"));
                result = sha256(plain).equals(recorded.get()) ? "VERIFIED" : "TAMPERED";
            } catch (javax.crypto.AEADBadTagException e) {
                result = "TAMPERED";
            }
        }
        audit.log(auth.getName(), "INTEGRITY_CHECK", documentId, result);
        return Map.of("result", result);
    }

    private boolean chainIsValid() {
        String previous = "0".repeat(64);
        for (var b : db.sql("SELECT * FROM integrity_ledger ORDER BY id").query().listOfRows()) {
            String expected = blockHash(previous, (UUID) b.get("document_id"), (String) b.get("file_hash"));
            if (!previous.equals(b.get("previous_hash")) || !expected.equals(b.get("block_hash"))) return false;
            previous = expected;
        }
        return true;
    }

    private String blockHash(String previous, UUID documentId, String fileHash) {
        return sha256((previous + "|" + documentId + "|" + fileHash).getBytes(StandardCharsets.UTF_8));
    }

    private String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}