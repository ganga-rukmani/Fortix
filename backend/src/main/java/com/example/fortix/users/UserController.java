package com.example.fortix.users;

import com.example.fortix.audit.AuditService;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/users")
public class UserController {

    record NewUser(String username, String email, String fullName, String password, String role) {}

    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;
    private final JdbcClient db;
    private final AuditService audit;

    public UserController(UserRepository users, RoleRepository roles, PasswordEncoder encoder,
                          JdbcClient db, AuditService audit) {
        this.users = users;
        this.roles = roles;
        this.encoder = encoder;
        this.db = db;
        this.audit = audit;
    }

    @GetMapping
    public List<Map<String, Object>> list() {
        return db.sql("""
                SELECT u.id, u.username, u.full_name AS name, u.active,
                       string_agg(r.name, ', ') AS roles
                FROM users u
                LEFT JOIN user_roles ur ON ur.user_id = u.id
                LEFT JOIN roles r ON r.id = ur.role_id
                GROUP BY u.id ORDER BY u.username""")
            .query().listOfRows();
    }

    @PostMapping
    public void create(@RequestBody NewUser req, Authentication auth) {
        if (req.username() == null || req.username().isBlank()
                || req.password() == null || req.password().length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Role role = roles.findByName(req.role())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST));
        User user = new User(req.username(), req.email(),
                encoder.encode(req.password()), req.fullName());
        user.getRoles().add(role);
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        audit.log(auth.getName(), "USER_CREATED", null, "SUCCESS");
    }

    @PutMapping("/{id}/active")
    public void setActive(@PathVariable UUID id, @RequestParam boolean value, Authentication auth) {
        db.sql("UPDATE users SET active = ? WHERE id = ? AND username <> ?")
            .params(value, id, auth.getName()).update();
        audit.log(auth.getName(), value ? "USER_ACTIVATED" : "USER_DEACTIVATED", null, "SUCCESS");
    }
}