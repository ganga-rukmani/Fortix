package com.example.fortix.sharing;

import com.example.fortix.audit.AuditService;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/documents/{documentId}/share")
public class ShareController {
    private final JdbcClient db;
    private final AuditService audit;

    public ShareController(JdbcClient db, AuditService audit) {
        this.db = db;
        this.audit = audit;
    }

    @PostMapping
    public void share(@PathVariable UUID documentId, @RequestParam String username,
                      @RequestParam(required = false) Integer days, Authentication auth) {
        checkAllowed(documentId, auth);
        if (days != null && days < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        OffsetDateTime expires = days == null ? null : OffsetDateTime.now().plusDays(days);

        int rows = db.sql("""
                INSERT INTO document_shares (document_id, shared_with, shared_by, expires_at)
                SELECT ?, u.id, me.id, ?
                FROM users u, users me WHERE u.username = ? AND me.username = ?
                ON CONFLICT (document_id, shared_with)
                DO UPDATE SET expires_at = EXCLUDED.expires_at, shared_by = EXCLUDED.shared_by""")
            .params(Arrays.asList(documentId, expires, username, auth.getName()))
            .update();
        if (rows == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        audit.log(auth.getName(), "SHARE", documentId, "SUCCESS");
    }

    @DeleteMapping
    public void revoke(@PathVariable UUID documentId, @RequestParam String username,
                       Authentication auth) {
        checkAllowed(documentId, auth);
        int rows = db.sql("""
                DELETE FROM document_shares WHERE document_id = ?
                AND shared_with = (SELECT id FROM users WHERE username = ?)""")
            .params(documentId, username).update();
        if (rows == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        audit.log(auth.getName(), "SHARE_REVOKED", documentId, "SUCCESS");
    }

    // only admins, document managers and the uploader can share
    private void checkAllowed(UUID documentId, Authentication auth) {
        boolean manager = auth.getAuthorities().stream().anyMatch(a ->
            List.of("ROLE_SYSTEM_ADMIN", "ROLE_DOCUMENT_MANAGER").contains(a.getAuthority()));
        boolean owner = db.sql("""
                SELECT count(*) FROM documents d JOIN users u ON u.id = d.uploaded_by
                WHERE d.id = ? AND u.username = ?""")
            .params(documentId, auth.getName()).query(Long.class).single() > 0;
        if (!manager && !owner) {
            audit.log(auth.getName(), "SHARE", documentId, "DENIED");
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }
}