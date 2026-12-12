package com.example.fortix.versions;

import com.example.fortix.audit.AuditService;
import com.example.fortix.integrity.LedgerService;
import com.example.fortix.storage.EncryptionService;
import io.minio.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/documents/{documentId}/versions")
public class VersionController {

    private static final Map<String, String> TYPES = Map.of(
        "pdf", "application/pdf",
        "doc", "application/msword",
        "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "jpg", "image/jpeg", "jpeg", "image/jpeg", "png", "image/png");

    private final JdbcClient db;
    private final MinioClient minio;
    private final EncryptionService encryption;
    private final AuditService audit;
    private final LedgerService ledger;
    private final String bucket;

    public VersionController(JdbcClient db, MinioClient minio, EncryptionService encryption,
                             AuditService audit, LedgerService ledger,
                             @Value("${app.minio.bucket}") String bucket) {
        this.db = db;
        this.minio = minio;
        this.encryption = encryption;
        this.audit = audit;
        this.ledger = ledger;
        this.bucket = bucket;
    }

    @GetMapping
    public List<Map<String, Object>> list(@PathVariable UUID documentId, Authentication auth) {
        checkAllowed(documentId, auth);
        return db.sql("""
                SELECT v.id, v.version_number AS version, v.original_filename AS filename,
                       v.file_size AS size, v.uploaded_at AS time, u.username AS uploader,
                       v.revision_description AS description
                FROM document_versions v JOIN users u ON u.id = v.uploaded_by
                WHERE v.document_id = ? ORDER BY v.version_number DESC""")
            .param(documentId).query().listOfRows();
    }

    @PostMapping
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> upload(@PathVariable UUID documentId,
                                      @RequestParam MultipartFile file,
                                      @RequestParam(required = false) String description,
                                      Authentication auth) throws Exception {
        checkAllowed(documentId, auth);

        String name = Objects.requireNonNullElse(file.getOriginalFilename(), "");
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (file.isEmpty() || !TYPES.containsKey(extension)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported or empty file");
        }

        byte[] content = file.getBytes();
        String hash = sha256(content);
        var encrypted = encryption.encrypt(content);

        UUID userId = db.sql("SELECT id FROM users WHERE username = ?")
            .param(auth.getName()).query(UUID.class).single();
        int next = db.sql("""
                SELECT coalesce(max(version_number), 0) + 1
                FROM document_versions WHERE document_id = ?""")
            .param(documentId).query(Integer.class).single();
        UUID versionId = UUID.randomUUID();
        String objectKey = documentId + "/" + versionId;

        db.sql("""
                INSERT INTO document_versions (id, document_id, version_number, storage_object_key,
                    original_filename, file_type, file_size, sha256_hash, encrypted_key,
                    key_iv, file_iv, uploaded_by, revision_description)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
            .params(Arrays.asList(versionId, documentId, next, objectKey, name, TYPES.get(extension),
                    file.getSize(), hash, encrypted.encryptedKey(), encrypted.keyIv(),
                    encrypted.fileIv(), userId, description))
            .update();

        db.sql("UPDATE documents SET current_version_id = ?, updated_at = now() WHERE id = ?")
            .params(versionId, documentId).update();

        minio.putObject(PutObjectArgs.builder().bucket(bucket).object(objectKey)
            .data(encrypted.data(), encrypted.data().length).build());

        ledger.record(documentId, hash);
        audit.log(auth.getName(), "NEW_VERSION", documentId, "SUCCESS");
        return Map.of("version", next, "sha256", hash);
    }

    @GetMapping("/{versionId}/download")
    public ResponseEntity<byte[]> download(@PathVariable UUID documentId,
                                           @PathVariable UUID versionId,
                                           Authentication auth) throws Exception {
        checkAllowed(documentId, auth);
        var rows = db.sql("""
                SELECT storage_object_key, original_filename, sha256_hash,
                       encrypted_key, key_iv, file_iv
                FROM document_versions WHERE id = ? AND document_id = ?""")
            .params(versionId, documentId).query().listOfRows();
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var row = rows.get(0);

        byte[] stored;
        try (var in = minio.getObject(GetObjectArgs.builder().bucket(bucket)
                .object((String) row.get("storage_object_key")).build())) {
            stored = in.readAllBytes();
        }
        byte[] plain = encryption.decrypt(stored, (byte[]) row.get("encrypted_key"),
                (byte[]) row.get("key_iv"), (byte[]) row.get("file_iv"));

        if (!sha256(plain).equals(row.get("sha256_hash"))) {
            audit.log(auth.getName(), "INTEGRITY_CHECK", documentId, "FAILED");
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Integrity check failed");
        }

        audit.log(auth.getName(), "DOWNLOAD_VERSION", documentId, "SUCCESS");
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename((String) row.get("original_filename"), StandardCharsets.UTF_8)
                .build().toString())
            .body(plain);
    }

    // only admins, document managers and the uploader of the document
    private void checkAllowed(UUID documentId, Authentication auth) {
        boolean manager = auth.getAuthorities().stream().anyMatch(a ->
            List.of("ROLE_SYSTEM_ADMIN", "ROLE_DOCUMENT_MANAGER").contains(a.getAuthority()));
        boolean owner = db.sql("""
                SELECT count(*) FROM documents d JOIN users u ON u.id = d.uploaded_by
                WHERE d.id = ? AND u.username = ?""")
            .params(documentId, auth.getName()).query(Long.class).single() > 0;
        if (!manager && !owner) {
            audit.log(auth.getName(), "VERSION_ACCESS", documentId, "DENIED");
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }

    private String sha256(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }
}