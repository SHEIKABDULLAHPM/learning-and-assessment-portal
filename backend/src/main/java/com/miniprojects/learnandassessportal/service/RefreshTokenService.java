package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AuthTokens;
import com.miniprojects.learnandassessportal.model.RefreshToken;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.RefreshTokenRepository;
import com.miniprojects.learnandassessportal.utils.JwtUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtUtils jwtUtils;

    @Value("${jwt.refresh-days:14}")
    private long refreshDays;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public String issueRefreshToken(User user, String ip, String userAgent) {
        String rawToken = generateRawToken();
        String hash = hashToken(rawToken);

        RefreshToken entity = RefreshToken.builder()
                .user(user)
                .tokenHash(hash)
                .issuedAt(LocalDateTime.now())
                .expiresAt(LocalDateTime.now().plusDays(refreshDays))
                .ipAddress(ip)
                .userAgent(userAgent)
                .build();

        refreshTokenRepository.save(entity);
        return rawToken;
    }

    @Transactional
    public AuthTokens rotateAndIssue(String rawToken, String ip, String userAgent) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token missing");
        }

        String hash = hashToken(rawToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));

        if (existing.getRevokedAt() != null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token revoked");
        }

        if (existing.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token expired");
        }

        existing.setRevokedAt(LocalDateTime.now());
        refreshTokenRepository.save(existing);

        User user = existing.getUser();
        String newRefreshToken = issueRefreshToken(user, ip, userAgent);
        String accessToken = jwtUtils.generateAccessToken(user);
        return new AuthTokens(accessToken, newRefreshToken, user.getRole().name(), user.getUserId());
    }

    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String hash = hashToken(rawToken);
        refreshTokenRepository.findByTokenHash(hash)
                .ifPresent(token -> {
                    token.setRevokedAt(LocalDateTime.now());
                    refreshTokenRepository.save(token);
                });
    }

    private String generateRawToken() {
        byte[] bytes = new byte[64];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to hash refresh token", e);
        }
    }
}
