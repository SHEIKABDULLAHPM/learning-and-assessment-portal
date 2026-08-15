package com.miniprojects.learnandassessportal.config;

import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@Profile("dev")
public class DataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    @Bean
    CommandLineRunner seedDefaultAccounts(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        return args -> {
            seedIfAbsent(userRepository, passwordEncoder,
                    "admin@example.com", "Admin User", "admin123", "ADMIN001", User.Role.ADMIN);
            seedIfAbsent(userRepository, passwordEncoder,
                    "instructor@example.com", "Instructor User", "instructor123", "INSTRUCTOR001", User.Role.INSTRUCTOR);
        };
    }

    private void seedIfAbsent(UserRepository repo, PasswordEncoder encoder,
                              String email, String fullName, String password, String authId, User.Role role) {
        // Check BOTH unique keys (email and authId): if a row was edited after
        // seeding (e.g. its email renamed) it may already own the authId while
        // the email looks free. Inserting then crashes on the auth_id unique
        // index and takes the whole application down, so skip instead.
        if (!repo.existsByEmail(email) && !repo.existsByAuthId(authId)) {
            User user = new User();
            user.setEmail(email);
            user.setFullName(fullName);
            user.setAuthId(authId);
            user.setPasswordHash(encoder.encode(password));
            user.setRole(role);
            repo.save(user);
            log.info("Seeded default {} account: {}", role, email);
        } else {
            log.info("Skipping default {} seed: {} (or authId {}) already present", role, email, authId);
        }
    }
}
