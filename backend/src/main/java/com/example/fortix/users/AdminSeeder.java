package com.example.fortix.users;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class AdminSeeder {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    CommandLineRunner seedAdmin(UserRepository users, RoleRepository roles,
                                PasswordEncoder encoder,
                                @Value("${app.admin.password}") String password) {
        return args -> {
            if (users.existsByUsername("admin")) return;
            User admin = new User("admin", "admin@fortix.local",
                    encoder.encode(password), "System Administrator");
            admin.getRoles().add(roles.findByName("SYSTEM_ADMIN").orElseThrow());
            users.save(admin);
        };
    }
}