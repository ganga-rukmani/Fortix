package com.example.fortix.audit;

import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;

@Service
@RestController
public class AuditService {
    private final JdbcClient db;

    public AuditService(JdbcClient db) { this.db = db; }

    public void log(String username, String action, UUID documentId, String result) {
        db.sql("INSERT INTO audit_logs (username, action, document_id, result) VALUES (?, ?, ?, ?)")
          .params(Arrays.asList(username, action, documentId, result))
          .update();
    }

    @GetMapping("/api/audit-logs")
    public List<Map<String, Object>> recent() {
        return db.sql("""
                SELECT a.id, a.username, a.action, d.document_code AS document,
                       a.result, a.created_at AS time
                FROM audit_logs a LEFT JOIN documents d ON d.id = a.document_id
                ORDER BY a.id DESC LIMIT 200""")
            .query().listOfRows();
    }
}