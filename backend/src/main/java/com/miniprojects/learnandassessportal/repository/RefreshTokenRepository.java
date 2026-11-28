package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByTokenHash(String tokenHash);
    int deleteByExpiresAtBefore(LocalDateTime time);
    java.util.List<RefreshToken> findByUser_UserIdAndRevokedAtIsNullAndExpiresAtAfter(Integer userId, LocalDateTime now);
    java.util.List<RefreshToken> findByRevokedAtIsNullAndExpiresAtBefore(LocalDateTime now);
    java.util.List<RefreshToken> findByRevokedAtIsNullAndIssuedAtBefore(LocalDateTime cutoff);
    void deleteByUser_UserId(Integer userId);
}
