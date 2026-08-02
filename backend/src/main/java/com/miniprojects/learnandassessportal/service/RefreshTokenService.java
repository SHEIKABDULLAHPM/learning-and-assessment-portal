package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AuthTokens;
import com.miniprojects.learnandassessportal.model.RefreshToken;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.RefreshTokenRepository;
import com.miniprojects.learnandassessportal.utils.JwtUtils;
import com.miniprojects.learnandassessportal.service.AuditLogService;
import com.miniprojects.learnandassessportal.security.ActiveSessionRegistry;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtUtils jwtUtils;
    private final AuditLogService auditLogService;
    private final ActiveSessionRegistry activeSessionRegistry;

    @Value("${jwt.refresh-days:14}")
    private long refreshDays;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @lombok.Value
    public static class IssueRefreshTokenResult {
        String refreshToken;
        boolean concurrentLoginDetected;
        int revokedSessions;
    }

    public String issueRefreshToken(User user, String ip, String userAgent) {
        return issueRefreshTokenWithSessionGuard(user, ip, userAgent).getRefreshToken();
    }

    @Transactional
    public IssueRefreshTokenResult issueRefreshTokenWithSessionGuard(User user, String ip, String userAgent) {
        LocalDateTime now = LocalDateTime.now();
        var activeTokens = refreshTokenRepository
                .findByUser_UserIdAndRevokedAtIsNullAndExpiresAtAfter(user.getUserId(), now);

        int revoked = 0;
        for (RefreshToken existing : activeTokens) {
            existing.setRevokedAt(now);
            refreshTokenRepository.save(existing);
            revoked += 1;
        }
        if (revoked > 0) {
            auditLogService.logEvent(
                    user.getEmail(),
                    user.getRole() == null ? null : user.getRole().name(),
                    "SESSION",
                    String.valueOf(user.getUserId()),
                    "REFRESH_SESSION_REVOKED",
                    null,
                    Map.of("revokedSessions", revoked),
                    ip,
                    userAgent,
                    "Refresh token rotation"
            );
        }

        String rawToken = generateRawToken();
        String hash = hashToken(rawToken);

        RefreshToken entity = RefreshToken.builder()
                .user(user)
                .tokenHash(hash)
                .issuedAt(now)
                .expiresAt(now.plusDays(refreshDays))
                .ipAddress(ip)
                .userAgent(userAgent)
                .build();

        refreshTokenRepository.save(entity);
        return new IssueRefreshTokenResult(rawToken, revoked > 0, revoked);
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
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token revoked (concurrent login detected)");
        }

        if (existing.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token expired");
        }

        existing.setRevokedAt(LocalDateTime.now());
        refreshTokenRepository.save(existing);

        User user = existing.getUser();
        String newRefreshToken = issueRefreshToken(user, ip, userAgent);
        long epoch = activeSessionRegistry.reuseOrMint(user.getUserId().longValue());
        String accessToken = jwtUtils.generateAccessToken(user, epoch);
        auditLogService.logEvent(
            user.getEmail(),
            user.getRole() == null ? null : user.getRole().name(),
            "SESSION",
            String.valueOf(user.getUserId()),
            "REFRESH_ROTATED",
            null,
            Map.of("issuedAt", LocalDateTime.now().toString()),
            ip,
            userAgent,
            "Refresh rotation"
        );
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
                    User user = token.getUser();
                    if (user != null) {
                        auditLogService.logEvent(
                                user.getEmail(),
                                user.getRole() == null ? null : user.getRole().name(),
                                "SESSION",
                                String.valueOf(user.getUserId()),
                                "REFRESH_REVOKED",
                                null,
                                Map.of("revokedAt", LocalDateTime.now().toString()),
                                token.getIpAddress(),
                                token.getUserAgent(),
                                "Logout"
                        );
                    }
                });
    }

    private String generateRawToken() {
        byte[] bytes = new byte[64];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getActiveSessions(Integer userId) {
        LocalDateTime now = LocalDateTime.now();
        List<RefreshToken> tokens = refreshTokenRepository
                .findByUser_UserIdAndRevokedAtIsNullAndExpiresAtAfter(userId, now);
        return tokens.stream().map(t -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", t.getId());
            m.put("ipAddress", t.getIpAddress() != null ? t.getIpAddress() : "");
            m.put("userAgent", t.getUserAgent() != null ? t.getUserAgent() : "");
            m.put("issuedAt", t.getIssuedAt() != null ? t.getIssuedAt().toString() : "");
            m.put("expiresAt", t.getExpiresAt().toString());
            m.put("isCurrent", false);
            return m;
        }).collect(Collectors.toList());
    }

    @Transactional
    public int revokeAllSessions(Integer userId) {
        LocalDateTime now = LocalDateTime.now();
        List<RefreshToken> active = refreshTokenRepository
                .findByUser_UserIdAndRevokedAtIsNullAndExpiresAtAfter(userId, now);
        for (RefreshToken token : active) {
            token.setRevokedAt(now);
            refreshTokenRepository.save(token);
        }
        return active.size();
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
