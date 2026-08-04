package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);
    void deleteByEmail(String email);
    int deleteByExpiresAtBefore(LocalDateTime time);
}
