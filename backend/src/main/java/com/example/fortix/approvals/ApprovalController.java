package com.example.fortix.approvals;

import com.example.fortix.audit.AuditService;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class ApprovalController {

    private static final List<String> MANAGERS = List.of("ROLE_SYSTEM_ADMIN", "ROLE_DOCUMENT_MANAGER");
    private static final List<String> REVIEWERS =
        List.of("ROLE_SYSTEM_ADMIN", "ROLE_DOCUMENT_MANAGER", "ROLE_LEGAL_OFFICER");

    private final JdbcClient db;
    private final AuditService audit;

    public ApprovalController(JdbcClient db, AuditService audit) {
        this.db = db;
        this.audit = audit;
    }

    @PostMapping("/documents/{id}/submit-review")
    public void submit(@PathVariable UUID id, Authentication auth) {
        if (!hasAny(auth, MANAGERS) && !isOwner(id, auth)) {
            audit.log(auth.getName(), "SUBMIT_REVIEW", id, "DENIED");
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        int rows = db.sql("""
                UPDATE documents SET status = 'SUBMITTED', updated_at = now()
                WHERE id = ? AND status IN ('DRAFT', 'REJECTED')""")
            .param(id).update();
        if (rows == 0) throw new ResponseStatusException(HttpStatus.CONFLICT);
        record(id, "SUBMITTED", auth, null);
        audit.log(auth.getName(), "SUBMIT_REVIEW", id, "SUCCESS");
    }

    @GetMapping("/approvals/pending")
    public List<Map<String, Object>> pending() {
        return db.sql("""
                SELECT d.id, d.document_code AS code, d.title, c.name AS category,
                       d.sensitivity_level AS sensitivity, u.username AS submitter
                FROM documents d
                JOIN categories c ON c.id = d.category_id
                JOIN users u ON u.id = d.uploaded_by
                WHERE d.status = 'SUBMITTED' ORDER BY d.updated_at""")
            .query().listOfRows();
    }

    @PostMapping("/approvals/{id}/decision")
    public void decide(@PathVariable UUID id, @RequestParam String decision,
                       @RequestParam(required = false) String comment, Authentication auth) {
        if (!decision.equals("APPROVED") && !decision.equals("REJECTED")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        if (decision.equals("REJECTED") && (comment == null || comment.isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reason is required");
        }
        if (isOwner(id, auth)) {
            audit.log(auth.getName(), decision, id, "DENIED");
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cannot review your own document");
        }
        int rows = db.sql("""
                UPDATE documents SET status = ?, updated_at = now()
                WHERE id = ? AND status = 'SUBMITTED'""")
            .params(decision, id).update();
        if (rows == 0) throw new ResponseStatusException(HttpStatus.CONFLICT);
        record(id, decision, auth, comment);
        audit.log(auth.getName(), decision, id, "SUCCESS");
    }

    @GetMapping("/documents/{id}/approval-history")
    public List<Map<String, Object>> history(@PathVariable UUID id, Authentication auth) {
        if (!hasAny(auth, REVIEWERS) && !isOwner(id, auth)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return db.sql("""
                SELECT a.event, a.comment, a.created_at AS time, u.username AS actor
                FROM document_approvals a JOIN users u ON u.id = a.actor
                WHERE a.document_id = ? ORDER BY a.id""")
            .param(id).query().listOfRows();
    }

    private void record(UUID id, String event, Authentication auth, String comment) {
        db.sql("""
                INSERT INTO document_approvals (document_id, event, actor, comment)
                SELECT ?, ?, id, ? FROM users WHERE username = ?""")
            .params(Arrays.asList(id, event, comment, auth.getName()))
            .update();
    }

    private boolean hasAny(Authentication auth, List<String> roles) {
        return auth.getAuthorities().stream().anyMatch(a -> roles.contains(a.getAuthority()));
    }

    private boolean isOwner(UUID id, Authentication auth) {
        return db.sql("""
                SELECT count(*) FROM documents d JOIN users u ON u.id = d.uploaded_by
                WHERE d.id = ? AND u.username = ?""")
            .params(id, auth.getName()).query(Long.class).single() > 0;
    }
}