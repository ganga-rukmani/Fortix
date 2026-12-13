package com.example.fortix.documents;

import com.example.fortix.audit.AuditService;
import com.example.fortix.integrity.LedgerService;
import com.example.fortix.storage.EncryptionService;
import io.minio.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private static final Map<String, String> TYPES = Map.of(
        "pdf", "application/pdf",
        "doc", "application/msword",
        "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "jpg", "image/jpeg", "jpeg", "image/jpeg", "png", "image/png");

        private static final String VISIBLE = """
        (? OR EXISTS (SELECT 1 FROM users me WHERE me.username = ? AND (
            d.uploaded_by = me.id
            OR d.sensitivity_level IN ('PUBLIC','INTERNAL')
            OR EXISTS (SELECT 1 FROM document_shares s
                       WHERE s.document_id = d.id AND s.shared_with = me.id
                         AND (s.expires_at IS NULL OR s.expires_at > now())))))""";
                         
    private final JdbcClient db;
    private final MinioClient minio;
    private final EncryptionService encryption;
    private final AuditService audit;
    private final LedgerService ledger;
    private final String bucket;

    public DocumentController(JdbcClient db, MinioClient minio, EncryptionService encryption,
                              AuditService audit, LedgerService ledger,
                              @Value("${app.minio.bucket}") String bucket) {
        this.db = db;
        this.minio = minio;
        this.encryption = encryption;
        this.audit = audit;
        this.ledger = ledger;
        this.bucket = bucket;
    }

    private boolean seesAll(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a ->
            List.of("ROLE_SYSTEM_ADMIN", "ROLE_DOCUMENT_MANAGER").contains(a.getAuthority()));
    }

    @GetMapping("/options")
    public Map<String, Object> options() {
        return Map.of(
            "categories", db.sql("SELECT id, name FROM categories ORDER BY id").query().listOfRows(),
            "departments", db.sql("SELECT id, name FROM departments ORDER BY id").query().listOfRows());
    }

    @PostMapping("/upload")
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> upload(
            @RequestParam MultipartFile file,
            @RequestParam String title,
            @RequestParam short categoryId,
            @RequestParam short departmentId,
            @RequestParam String sensitivity,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String caseReference,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate documentDate,
            Authentication auth) throws Exception {

        String name = Objects.requireNonNullElse(file.getOriginalFilename(), "");
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        if (file.isEmpty() || !TYPES.containsKey(extension)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported or empty file");
        }

        byte[] content = file.getBytes();
        String hash = HexFormat.of().formatHex(
            MessageDigest.getInstance("SHA-256").digest(content));
        var encrypted = encryption.encrypt(content);

        UUID userId = db.sql("SELECT id FROM users WHERE username = ?")
            .param(auth.getName()).query(UUID.class).single();
        UUID documentId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        String code = "DOC-" + documentId.toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String objectKey = documentId + "/" + versionId;

        db.sql("""
                INSERT INTO documents (id, document_code, title, description, category_id,
                    department_id, uploaded_by, document_date, sensitivity_level, case_reference)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
            .params(Arrays.asList(documentId, code, title, description, categoryId,
                    departmentId, userId, documentDate, sensitivity, caseReference))
            .update();

        db.sql("""
                INSERT INTO document_versions (id, document_id, version_number, storage_object_key,
                    original_filename, file_type, file_size, sha256_hash, encrypted_key,
                    key_iv, file_iv, uploaded_by)
                VALUES (?, ?, 1, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
            .params(versionId, documentId, objectKey, name, TYPES.get(extension), file.getSize(),
                    hash, encrypted.encryptedKey(), encrypted.keyIv(), encrypted.fileIv(), userId)
            .update();

        db.sql("UPDATE documents SET current_version_id = ? WHERE id = ?")
            .params(versionId, documentId).update();

        // A storage failure rolls back the database rows
        minio.putObject(PutObjectArgs.builder().bucket(bucket).object(objectKey)
            .data(encrypted.data(), encrypted.data().length).build());

        ledger.record(documentId, hash);
        audit.log(auth.getName(), "UPLOAD", documentId, "SUCCESS");
        return Map.of("id", documentId, "code", code, "sha256", hash);
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(defaultValue = "") String q,
                                          Authentication auth) {
        String sql = """
            SELECT d.id, d.document_code AS code, d.title, c.name AS category,
                   d.sensitivity_level AS sensitivity, d.status, v.original_filename AS filename
            FROM documents d
            JOIN categories c ON c.id = d.category_id
            JOIN document_versions v ON v.id = d.current_version_id
            WHERE (d.title ILIKE ? OR d.document_code ILIKE ?) AND
            """ + VISIBLE + " ORDER BY d.created_at DESC LIMIT 100";

        return db.sql(sql)
            .params("%" + q + "%", "%" + q + "%", seesAll(auth), auth.getName())
            .query().listOfRows();
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable UUID id,
                                           Authentication auth) throws Exception {
        String sql = """
            SELECT v.storage_object_key, v.original_filename, v.sha256_hash,
                   v.encrypted_key, v.key_iv, v.file_iv
            FROM documents d JOIN document_versions v ON v.id = d.current_version_id
            WHERE d.id = ? AND
            """ + VISIBLE;

        var rows = db.sql(sql)
            .params(id, seesAll(auth), auth.getName())
            .query().listOfRows();
        if (rows.isEmpty()) {
            audit.log(auth.getName(), "DOWNLOAD", id, "DENIED");
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        var row = rows.get(0);

        byte[] stored;
        try (var in = minio.getObject(GetObjectArgs.builder().bucket(bucket)
                .object((String) row.get("storage_object_key")).build())) {
            stored = in.readAllBytes();
        }
        byte[] plain = encryption.decrypt(stored, (byte[]) row.get("encrypted_key"),
                (byte[]) row.get("key_iv"), (byte[]) row.get("file_iv"));

        String hash = HexFormat.of().formatHex(
            MessageDigest.getInstance("SHA-256").digest(plain));
        if (!hash.equals(row.get("sha256_hash"))) {
            audit.log(auth.getName(), "INTEGRITY_CHECK", id, "FAILED");
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Integrity check failed");
        }

        audit.log(auth.getName(), "DOWNLOAD", id, "SUCCESS");
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_OCTET_STREAM)
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename((String) row.get("original_filename"), StandardCharsets.UTF_8)
                .build().toString())
            .body(plain);
    }
}