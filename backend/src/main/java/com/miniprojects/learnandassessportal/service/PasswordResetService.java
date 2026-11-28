package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.PasswordResetToken;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.PasswordResetTokenRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.ActiveSessionRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;

@Service
public class PasswordResetService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32;

    private final PasswordResetTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailDispatcher emailDispatcher;
    private final RefreshTokenService refreshTokenService;
    private final ActiveSessionRegistry activeSessionRegistry;

    @Value("${app.reset-token.expiry-minutes:30}")
    private long tokenExpiryMinutes;

    @Value("${app.reset-token.base-url:http://localhost:3000}")
    private String resetBaseUrl;

    public PasswordResetService(PasswordResetTokenRepository tokenRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            EmailDispatcher emailDispatcher) {
        this(tokenRepository, userRepository, passwordEncoder, emailDispatcher, null, null);
    }

    @Autowired
    public PasswordResetService(PasswordResetTokenRepository tokenRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            EmailDispatcher emailDispatcher,
            RefreshTokenService refreshTokenService,
            ActiveSessionRegistry activeSessionRegistry) {
        this.tokenRepository = tokenRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailDispatcher = emailDispatcher;
        this.refreshTokenService = refreshTokenService;
        this.activeSessionRegistry = activeSessionRegistry;
    }

    /**
     * Generates a fresh, secure, time-limited password reset link for the email
     * and dispatches it. Always returns success to the caller so the endpoint
     * never leaks which emails exist; unknown addresses simply receive no email.
     *
     * Requesting a new link invalidates any previously issued (unused) link for
     * the same address (strict single-active-link-per-email model).
     */
    @Transactional
    public void requestReset(String rawEmail) {
        String email = rawEmail == null ? "" : rawEmail.trim().toLowerCase();
        boolean userExists = userRepository.findByEmail(email).isPresent();

        // Prune any previously unused links for this address so each request
        // invalidates the previous one.
        tokenRepository.deleteByEmail(email);

        if (!userExists) {
            return;
        }

        String token = generateToken();
        PasswordResetToken record = PasswordResetToken.builder()
                .email(email)
                .tokenHash(hashToken(token))
                .expiresAt(LocalDateTime.now().plusMinutes(tokenExpiryMinutes))
                .build();
        tokenRepository.save(record);

        String resetLink = resetBaseUrl + "/reset-password?token=" + token;
        emailDispatcher.sendPasswordResetLink(email, "Reset your password", buildEmailBody(resetLink));
    }

    /**
     * Validates a reset token (must be unused and unexpired) and, on success,
     * consumes it (single use) and updates the user's password.
     */
    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        String token = rawToken == null ? "" : rawToken.trim();
        if (token.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired reset link");
        }

        validatePasswordStrength(newPassword);

        PasswordResetToken record = tokenRepository.findByTokenHash(hashToken(token))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Invalid or expired reset link"));

        if (record.isUsed()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This reset link has already been used. Please request a new one.");
        }
        if (record.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This reset link has expired. Please request a new one.");
        }

        User user = userRepository.findByEmail(record.getEmail())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        // Revoke all active sessions & refresh tokens so stolen credentials cannot survive reset.
        if (refreshTokenService != null && user.getUserId() != null) {
            refreshTokenService.revokeAllSessions(user.getUserId());
        }
        if (activeSessionRegistry != null && user.getUserId() != null) {
            activeSessionRegistry.mint(user.getUserId().longValue());
        }

        // Mark the token as consumed (single use).
        record.setUsed(true);
        tokenRepository.save(record);
    }

    /**
     * Hourly sweep of expired reset tokens so the table cannot grow unbounded.
     */
    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void cleanupExpiredTokens() {
        int deleted = tokenRepository.deleteByExpiresAtBefore(LocalDateTime.now());
        if (deleted > 0) {
            org.slf4j.LoggerFactory.getLogger(PasswordResetService.class)
                    .info("Cleaned up {} expired password reset tokens", deleted);
        }
    }

    private String buildEmailBody(String resetLink) {
        long minutes = tokenExpiryMinutes;
        return "<div style=\"font-family:Arial,sans-serif;max-width:480px;margin:0 auto;padding:24px;"
                + "border:1px solid #e5e7eb;border-radius:12px;\">"
                + "<h2 style=\"color:#1f2937;margin:0 0 8px;\">Password Reset Request</h2>"
                + "<p style=\"color:#6b7280;font-size:14px;\">We received a request to reset your password. "
                + "Click the button below to choose a new password. This link is single-use and expires in "
                + minutes + " minutes.</p>"
                + "<div style=\"text-align:center;margin:16px 0;\">"
                + "<a href=\"" + resetLink + "\" style=\"display:inline-block;background:#4f46e5;color:#ffffff;"
                + "text-decoration:none;font-weight:600;padding:12px 24px;border-radius:8px;\">Reset password</a>"
                + "</div>"
                + "<p style=\"color:#9ca3af;font-size:12px;\">If the button doesn't work, copy and paste this link "
                + "into your browser:</p>"
                + "<p style=\"color:#6b7280;font-size:12px;word-break:break-all;\">" + resetLink + "</p>"
                + "<p style=\"color:#9ca3af;font-size:12px;\">If you didn't request this, you can safely ignore "
                + "this email — your password won't be changed.</p></div>";
    }

    private String generateToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private void validatePasswordStrength(String password) {
        if (password == null || password.length() < 8 || !password.matches(".*[A-Z].*")
                || !password.matches(".*\\d.*")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Password must be at least 8 characters with at least one uppercase letter and one digit");
        }
    }
}
