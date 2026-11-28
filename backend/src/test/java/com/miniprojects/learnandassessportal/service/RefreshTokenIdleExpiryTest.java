package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AuthTokens;
import com.miniprojects.learnandassessportal.model.RefreshToken;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.RefreshTokenRepository;
import com.miniprojects.learnandassessportal.security.ActiveSessionRegistry;
import com.miniprojects.learnandassessportal.utils.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Pins the server-side inactivity cutoff on refresh-token rotation.
 *
 * <p>{@code jwt.session-idle-minutes} is measured from the token's {@code issuedAt},
 * which every rotation refreshes. A tab that keeps working therefore never trips it,
 * while a session nobody has touched (or that the browser abandoned) is closed with a
 * 401 the frontend turns into an automatic sign-out. {@code 0} disables the check.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RefreshTokenIdleExpiryTest {

    private static final String RAW_TOKEN = "raw-refresh-token";

    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private JwtUtils jwtUtils;
    @Mock private AuditLogService auditLogService;
    @Mock private ActiveSessionRegistry activeSessionRegistry;

    @InjectMocks private RefreshTokenService refreshTokenService;

    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .userId(1)
                .email("student@example.com")
                .role(User.Role.STUDENT)
                .build();
        ReflectionTestUtils.setField(refreshTokenService, "refreshDays", 14L);
        ReflectionTestUtils.setField(refreshTokenService, "sessionIdleMinutes", 60L);
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(freshToken()));
        when(refreshTokenRepository
                .findByUser_UserIdAndRevokedAtIsNullAndExpiresAtAfter(any(), any()))
                .thenReturn(List.of());
        when(activeSessionRegistry.reuseOrMint(anyLong())).thenReturn(5L);
        when(jwtUtils.generateAccessToken(any(User.class), anyLong())).thenReturn("new-access-token");
    }

    private RefreshToken freshToken() {
        return RefreshToken.builder()
                .id(10L)
                .user(user)
                .tokenHash("hashed")
                .issuedAt(LocalDateTime.now().minusMinutes(5))
                .createdAt(LocalDateTime.now().minusMinutes(5))
                .expiresAt(LocalDateTime.now().plusDays(14))
                .revoked(false)
                .build();
    }

    private RefreshToken tokenIssuedMinutesAgo(long minutes) {
        return RefreshToken.builder()
                .id(10L)
                .user(user)
                .tokenHash("hashed")
                .issuedAt(LocalDateTime.now().minusMinutes(minutes))
                .createdAt(LocalDateTime.now().minusMinutes(minutes))
                .expiresAt(LocalDateTime.now().plusDays(14))
                .revoked(false)
                .build();
    }

    @Test
    void aTokenThatHasNotBeenUsedForTheIdleWindowIsRejected() {
        when(refreshTokenRepository.findByTokenHash(anyString()))
                .thenReturn(Optional.of(tokenIssuedMinutesAgo(90)));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> refreshTokenService.rotateAndIssue(RAW_TOKEN, "127.0.0.1", "JUnit"));

        assertEquals(401, ex.getStatusCode().value());
        assertTrue(String.valueOf(ex.getReason()).contains("inactivity"),
                "the student must be told why they were signed out: " + ex.getReason());
        // No new session is minted for an idle token.
        verifyNoInteractions(jwtUtils);
        assertNotNull(ex.getReason());
    }

    @Test
    void anIdleTokenIsRevokedSoItCannotBeReplayed() {
        RefreshToken idle = tokenIssuedMinutesAgo(90);
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.of(idle));

        assertThrows(ResponseStatusException.class,
                () -> refreshTokenService.rotateAndIssue(RAW_TOKEN, "127.0.0.1", "JUnit"));

        assertNotNull(idle.getRevokedAt(), "the abandoned token must be revoked");
        verify(refreshTokenRepository).save(idle);
        // The access token still sitting in the browser must die with the session, not
        // linger for the rest of its 15-minute lifetime. The service therefore advances
        // the session epoch (exactly what logout does); the transaction is declared
        // noRollbackFor=SessionIdleExpiredException so the revoke + mint commit.
        verify(activeSessionRegistry).mint(1L);
    }

    @Test
    void theIdleRejectionUsesTheNoRollbackExceptionSubtype() {
        when(refreshTokenRepository.findByTokenHash(anyString()))
                .thenReturn(Optional.of(tokenIssuedMinutesAgo(90)));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> refreshTokenService.rotateAndIssue(RAW_TOKEN, "127.0.0.1", "JUnit"));

        // A plain ResponseStatusException subclass would be rolled back, silently
        // leaving the abandoned refresh token replayable (caught by a live probe).
        assertTrue(ex instanceof RefreshTokenService.SessionIdleExpiredException,
                "idle rejection must carry the noRollback exception type, got: " + ex.getClass());
    }

    @Test
    void aTokenUsedInsideTheIdleWindowRotatesNormally() {
        AuthTokens tokens = refreshTokenService.rotateAndIssue(RAW_TOKEN, "127.0.0.1", "JUnit");

        assertEquals("new-access-token", tokens.getAccessToken());
        assertNotNull(tokens.getRefreshToken());
        assertTrue(tokens.getRefreshToken().length() > 20);
    }

    @Test
    void zeroDisablesTheIdleCheck() {
        ReflectionTestUtils.setField(refreshTokenService, "sessionIdleMinutes", 0L);
        when(refreshTokenRepository.findByTokenHash(anyString()))
                .thenReturn(Optional.of(tokenIssuedMinutesAgo(600)));

        AuthTokens tokens = refreshTokenService.rotateAndIssue(RAW_TOKEN, "127.0.0.1", "JUnit");

        assertEquals("new-access-token", tokens.getAccessToken());
        verify(jwtUtils).generateAccessToken(eq(user), anyLong());
    }
}
