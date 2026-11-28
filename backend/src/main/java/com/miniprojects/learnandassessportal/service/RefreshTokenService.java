package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AuthTokens;
import com.miniprojects.learnandassessportal.model.RefreshToken;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.RefreshTokenRepository;
import com.miniprojects.learnandassessportal.utils.JwtUtils;
import com.miniprojects.learnandassessportal.security.ActiveSessionRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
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

    /**
     * Maximum gap allowed between two refreshes. Each rotation stamps a fresh
     * `issuedAt`, so this measures genuine inactivity rather than session age –
     * a tab that keeps working (or an exam being proctored) refreshes well
     * inside the window, while an abandoned session is cut off. `0` disables
     * the check.
     */
    @Value("${jwt.session-idle-minutes:60}")
    private long sessionIdleMinutes;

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
            existing.setRevoked(true);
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

    /**
     * Thrown when a refresh token has been unused for longer than
     * {@code jwt.session-idle-minutes}. Extends {@link ResponseStatusException} so
     * clients still receive the usual 401 JSON body, but it is declared as
     * {@code noRollbackFor} on {@link #rotateAndIssue} – the point of an idle
     * timeout is to END the session, so the revoke + audit row written just before
     * the refusal MUST commit. (Without that, the revocation was silently rolled
     * back and the token stayed replayable.)
     */
    public static class SessionIdleExpiredException extends ResponseStatusException {
        public SessionIdleExpiredException(String reason) {
            super(HttpStatus.UNAUTHORIZED, reason);
        }
    }

    /**
     * Rotates a refresh token and mints a fresh access token.
     *
     * <p>{@code noRollbackFor} covers exactly one case: the inactivity cutoff. Every
     * other failure in this method throws before writing anything, so rolling back is
     * correct there; the idle branch writes the revocation (and bumps the session epoch)
     * and then rejects, which must survive.
     */
    @Transactional(noRollbackFor = SessionIdleExpiredException.class)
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

        // Idle-session cutoff: a refresh token that has not been used for
        // `jwt.session-idle-minutes` is treated as an abandoned session.
        if (sessionIdleMinutes > 0 && existing.getIssuedAt() != null) {
            LocalDateTime idleCutoff = LocalDateTime.now().minusMinutes(sessionIdleMinutes);
            if (existing.getIssuedAt().isBefore(idleCutoff)) {
                existing.setRevokedAt(LocalDateTime.now());
                existing.setRevoked(true);
                refreshTokenRepository.save(existing);
                User idleUser = existing.getUser();
                if (idleUser != null) {
                    // Invalidate the access token that is still alive in the browser:
                    // advancing the session epoch makes JwtAuthenticationFilter reject it
                    // immediately instead of letting an abandoned session keep calling the
                    // API for the rest of the 15-minute access-token lifetime.
                    activeSessionRegistry.mint(idleUser.getUserId().longValue());
                    auditLogService.logEvent(
                            idleUser.getEmail(),
                            idleUser.getRole() == null ? null : idleUser.getRole().name(),
                            "SESSION",
                            String.valueOf(idleUser.getUserId()),
                            "REFRESH_IDLE_EXPIRED",
                            null,
                            Map.of("issuedAt", existing.getIssuedAt().toString(),
                                    "idleMinutes", sessionIdleMinutes),
                            ip,
                            userAgent,
                            "Session idle timeout"
                    );
                }
                throw new SessionIdleExpiredException(
                        "Session expired due to inactivity. Please sign in again.");
            }
        }

        existing.setRevokedAt(LocalDateTime.now());
        existing.setRevoked(true);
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
                    token.setRevoked(true);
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
            token.setRevoked(true);
            refreshTokenRepository.save(token);
        }
        return active.size();
    }

    @Scheduled(fixedDelay = 60000)
    @Transactional
    public void purgeExpiredAndIdleSessions() {
        LocalDateTime now = LocalDateTime.now();
        List<RefreshToken> toRevoke = new java.util.ArrayList<>();

        // 1. Mark expired tokens as revoked
        List<RefreshToken> expired = refreshTokenRepository.findByRevokedAtIsNullAndExpiresAtBefore(now);
        for (RefreshToken t : expired) {
            t.setRevokedAt(now);
            t.setRevoked(true);
            toRevoke.add(t);
        }

        // 2. Invalidate idle sessions
        if (sessionIdleMinutes > 0) {
            LocalDateTime idleCutoff = now.minusMinutes(sessionIdleMinutes);
            List<RefreshToken> idleTokens = refreshTokenRepository.findByRevokedAtIsNullAndIssuedAtBefore(idleCutoff);
            for (RefreshToken t : idleTokens) {
                t.setRevokedAt(now);
                t.setRevoked(true);
                if (t.getUser() != null) {
                    activeSessionRegistry.mint(t.getUser().getUserId().longValue());
                }
                toRevoke.add(t);
            }
        }

        if (!toRevoke.isEmpty()) {
            refreshTokenRepository.saveAll(toRevoke);
        }

        // 3. Purge tokens expired more than 7 days ago to prevent unbounded table growth
        refreshTokenRepository.deleteByExpiresAtBefore(now.minusDays(7));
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
