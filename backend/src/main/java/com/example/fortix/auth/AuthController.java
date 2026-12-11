package com.example.fortix.auth;

import com.example.fortix.audit.AuditService;
import com.example.fortix.users.*;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    record LoginRequest(String username, String password) {}

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;
    private final AuditService audit;

    public AuthController(UserRepository users, PasswordEncoder passwords,
                          JwtEncoder jwt, AuditService audit) {
        this.users = users;
        this.passwords = passwords;
        this.jwt = jwt;
        this.audit = audit;
    }

    @PostMapping("/login")
    Map<String, String> login(@RequestBody LoginRequest req) {
        User user = users.findByUsername(req.username())
            .filter(User::isActive)
            .filter(u -> req.password() != null
                    && passwords.matches(req.password(), u.getPasswordHash()))
            .orElse(null);

        if (user == null) {
            audit.log(req.username(), "LOGIN", null, "FAILED");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        audit.log(user.getUsername(), "LOGIN", null, "SUCCESS");

        var claims = JwtClaimsSet.builder()
            .subject(user.getUsername())
            .claim("roles", user.getRoles().stream().map(Role::getName).toList())
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(3600))
            .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();

        return Map.of("token",
            jwt.encode(JwtEncoderParameters.from(header, claims)).getTokenValue());
    }

    @GetMapping("/me")
    Map<String, Object> me(Authentication auth) {
        return Map.of("username", auth.getName(),
                      "roles", auth.getAuthorities().stream().map(Object::toString).toList());
    }
}