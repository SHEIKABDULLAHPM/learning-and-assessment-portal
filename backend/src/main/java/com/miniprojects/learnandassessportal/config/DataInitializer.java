package com.miniprojects.learnandassessportal.config;

import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class DataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    @Bean
    CommandLineRunner seedDefaultAccounts(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        return args -> {
            seedIfAbsent(userRepository, passwordEncoder,
                    "faculty@example.com", "Faculty User", "faculty123", "FACULTY001", User.Role.FACULTY);
            seedIfAbsent(userRepository, passwordEncoder,
                    "instructor@example.com", "Instructor User", "instructor123", "INSTRUCTOR001", User.Role.INSTRUCTOR);
            // ensureDefaultAccount(userRepository, passwordEncoder,
            //     "faculty@example.com", "Faculty User", "faculty123", "FACULTY001", User.Role.FACULTY);
            // ensureDefaultAccount(userRepository, passwordEncoder,
            //     "instructor@example.com", "Instructor User", "instructor123", "INSTRUCTOR001", User.Role.INSTRUCTOR);
        };
    }

    private void seedIfAbsent(UserRepository repo, PasswordEncoder encoder,
                              String email, String fullName, String password, String authId, User.Role role) {
        if (!repo.existsByEmail(email)) {
            User user = new User();
            user.setEmail(email);
            user.setFullName(fullName);
            user.setAuthId(authId);
            user.setPasswordHash(encoder.encode(password));
            user.setRole(role);
            repo.save(user);
            log.info("Seeded default {} account: {}", role, email);
        }
    }

    private void ensureDefaultAccount(UserRepository repo,
                                      PasswordEncoder encoder,
                                      String email,
                                      String fullName,
                                      String password,
                                      String authId,
                                      User.Role role) {
        repo.findByEmail(email).ifPresent(user -> {
            boolean changed = false;
            if (user.getAuthId() == null || user.getAuthId().isBlank()) {
                user.setAuthId(authId);
                changed = true;
            }
            if (user.getRole() != role) {
                user.setRole(role);
                changed = true;
            }
            if (!encoder.matches(password, user.getPasswordHash())) {
                user.setPasswordHash(encoder.encode(password));
                changed = true;
            }
            if (user.getFullName() == null || user.getFullName().isBlank()) {
                user.setFullName(fullName);
                changed = true;
            }
            if (changed) {
                repo.save(user);
                log.info("Normalized default account {}", email);
            }
        });
    }
}
