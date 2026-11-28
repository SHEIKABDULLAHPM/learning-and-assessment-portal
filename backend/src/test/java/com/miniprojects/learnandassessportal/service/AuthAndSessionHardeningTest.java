package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.controller.ProfileController;
import com.miniprojects.learnandassessportal.dto.ChangePasswordRequest;
import com.miniprojects.learnandassessportal.model.PasswordResetToken;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.PasswordResetTokenRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.ActiveSessionRegistry;
import com.miniprojects.learnandassessportal.utils.JwtUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthAndSessionHardeningTest {

    @Mock private PasswordResetTokenRepository tokenRepository;
    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private EmailDispatcher emailDispatcher;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private ActiveSessionRegistry activeSessionRegistry;

    @Mock private CourseRepository courseRepository;
    @Mock private CourseEnrollmentRepository enrollmentRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentResultRepository assessmentResultRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private JwtUtils jwtUtils;
    @Mock private CodingProfileService codingProfileService;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private ProctoringSessionRepository proctoringSessionRepository;

    @InjectMocks private ProfileController profileController;
    @InjectMocks private AuthService authService;

    @Test
    void passwordResetRevokesAllRefreshTokensAndMintsNewSessionEpoch() throws Exception {
        PasswordResetService service = new PasswordResetService(
                tokenRepository, userRepository, passwordEncoder, emailDispatcher,
                refreshTokenService, activeSessionRegistry);

        String rawToken = "reset-token-123";
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
        String tokenHash = HexFormat.of().formatHex(digest);

        User user = User.builder().userId(42).email("stu@bitsathy.ac.in").role(User.Role.STUDENT)
                .accountStatus(User.AccountStatus.ACTIVE).build();
        PasswordResetToken rec = PasswordResetToken.builder()
                .email("stu@bitsathy.ac.in")
                .tokenHash(tokenHash)
                .used(false)
                .expiresAt(LocalDateTime.now().plusMinutes(10))
                .build();

        when(tokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(rec));
        when(userRepository.findByEmail("stu@bitsathy.ac.in")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("NewPass1")).thenReturn("$2a$encoded");

        service.resetPassword(rawToken, "NewPass1");

        verify(refreshTokenService).revokeAllSessions(42);
        verify(activeSessionRegistry).mint(42L);
    }

    @Test
    void profileEndpointsRejectInactiveUserAndInvalidatedEpochAndRevokeOnPasswordChange() {
        ReflectionTestUtils.setField(profileController, "accessMinutes", 15L);
        ReflectionTestUtils.setField(profileController, "refreshDays", 14L);
        ReflectionTestUtils.setField(profileController, "cookieSameSite", "Strict");

        User inactiveUser = User.builder().userId(7).email("inact@bitsathy.ac.in").role(User.Role.STUDENT)
                .accountStatus(User.AccountStatus.INACTIVE).build();
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer tok-7");

        when(jwtUtils.validateToken("tok-7")).thenReturn(true);
        when(jwtUtils.getUserIdFromToken("tok-7")).thenReturn(7);
        when(jwtUtils.getSessionEpochFromToken("tok-7")).thenReturn(2L);
        when(activeSessionRegistry.isValid(7L, 2L)).thenReturn(true);
        when(userRepository.findById(7)).thenReturn(Optional.of(inactiveUser));

        ResponseStatusException inactEx = assertThrows(ResponseStatusException.class,
                () -> profileController.getProfile(req));
        assertEquals(HttpStatus.FORBIDDEN, inactEx.getStatusCode());

        // Stale session epoch must fail with 401
        when(activeSessionRegistry.isValid(7L, 2L)).thenReturn(false);
        ResponseStatusException epochEx = assertThrows(ResponseStatusException.class,
                () -> profileController.getProfile(req));
        assertEquals(HttpStatus.UNAUTHORIZED, epochEx.getStatusCode());

        // Password change revokes old refresh tokens, mints new epoch, and re-issues cookies
        User activeUser = User.builder().userId(7).email("act@bitsathy.ac.in").role(User.Role.STUDENT)
                .accountStatus(User.AccountStatus.ACTIVE).passwordHash("$old").build();
        when(activeSessionRegistry.isValid(7L, 2L)).thenReturn(true);
        when(userRepository.findById(7)).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("OldPass1", "$old")).thenReturn(true);
        when(passwordEncoder.encode("NewPass1")).thenReturn("$new");
        when(activeSessionRegistry.mint(7L)).thenReturn(3L);
        when(jwtUtils.generateAccessToken(activeUser, 3L)).thenReturn("new-jwt");
        when(refreshTokenService.issueRefreshToken(any(), any(), any())).thenReturn("new-ref");

        ChangePasswordRequest cpReq = new ChangePasswordRequest();
        cpReq.setCurrentPassword("OldPass1");
        cpReq.setNewPassword("NewPass1");
        MockHttpServletResponse res = new MockHttpServletResponse();

        ResponseEntity<?> out = profileController.changePassword(cpReq, req, res);
        assertEquals(HttpStatus.OK, out.getStatusCode());
        verify(refreshTokenService).revokeAllSessions(7);
        verify(activeSessionRegistry).mint(7L);
        assertEquals(2, res.getCookies().length);
    }

    @Test
    void inactiveUserCannotBypassCheck() {
        User inactive = User.builder().userId(9).email("blocked@bitsathy.ac.in")
                .accountStatus(User.AccountStatus.INACTIVE).build();
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> ReflectionTestUtils.invokeMethod(authService, "assertActive", inactive));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }
}

