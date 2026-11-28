package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.service.AuthService;
import com.miniprojects.learnandassessportal.service.AuditLogService;
import com.miniprojects.learnandassessportal.service.PasswordResetService;
import com.miniprojects.learnandassessportal.service.ProctoringService;
import com.miniprojects.learnandassessportal.service.RateLimiterService;
import com.miniprojects.learnandassessportal.service.RefreshTokenService;
import com.miniprojects.learnandassessportal.security.ActiveSessionRegistry;
import com.miniprojects.learnandassessportal.utils.JwtUtils;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Objects;

@RestController
// @RequiredArgsConstructor

@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private  AuthService authService;
    @Autowired
    private  RefreshTokenService refreshTokenService;
    @Autowired
    private  ProctoringService proctoringService;
    @Autowired
    private  JwtUtils jwtUtils;
    @Autowired
    private  AuditLogService auditLogService;
    @Autowired
    private  RateLimiterService rateLimiterService;
    @Autowired
    private  PasswordResetService passwordResetService;
    @Autowired 
    private  ActiveSessionRegistry activeSessionRegistry;

    @Value("${jwt.access-minutes:15}")
    private long accessMinutes;

    @Value("${jwt.refresh-days:14}")
    private long refreshDays;

    @Value("${security.cookie.secure:false}")
    private boolean cookieSecure;

    @Value("${security.cookie.same-site:Lax}")
    private String cookieSameSite;

    private static String authIdValue(User user) {
        return Objects.toString(user.getAuthId(), "");
    }

    @Value("${security.cookie.domain:}")
    private String cookieDomain;

    private Cookie buildAccessCookie(String token) {
        Cookie cookie = new Cookie("access_token", token);
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath("/");
        cookie.setMaxAge((int) (accessMinutes * 60));
        if (cookieDomain != null && !cookieDomain.isBlank()) {
            cookie.setDomain(cookieDomain);
        }
        cookie.setAttribute("SameSite", cookieSameSite);
        return cookie;
    }

    private Cookie buildRefreshCookie(String token) {
        Cookie cookie = new Cookie("refresh_token", token);
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath("/assessment/api/auth");
        cookie.setMaxAge((int) (refreshDays * 24 * 60 * 60));
        if (cookieDomain != null && !cookieDomain.isBlank()) {
            cookie.setDomain(cookieDomain);
        }
        cookie.setAttribute("SameSite", cookieSameSite);
        return cookie;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        rateLimiterService.assertAllowed("register:" + request.getEmail(), 3, 3600);
        User user = authService.register(request);
        String accessToken = authService.generateAccessTokenForUser(user);
        RefreshTokenService.IssueRefreshTokenResult refreshIssue = refreshTokenService
                .issueRefreshTokenWithSessionGuard(
                        user,
                        httpRequest.getRemoteAddr(),
                        httpRequest.getHeader("User-Agent"));
        httpResponse.addCookie(buildAccessCookie(accessToken));
        httpResponse.addCookie(buildRefreshCookie(refreshIssue.getRefreshToken()));

        AuthResponse response = new AuthResponse("User registered successfully", user.getRole().name(), null);
        response.setUserId(user.getUserId());
        response.setAuthId(user.getAuthId());
        applyConcurrentLoginMetadata(response, refreshIssue, user, httpRequest);
        auditLogService.logEvent(
                user.getEmail(),
                user.getRole().name(),
                "USER",
                String.valueOf(user.getUserId()),
                "LOGIN_REGISTER",
                null,
                Map.of("role", user.getRole().name(), "authId", authIdValue(user)),
                httpRequest.getRemoteAddr(),
                httpRequest.getHeader("User-Agent"),
                null);
        if (refreshIssue.isConcurrentLoginDetected()) {
            auditLogService.logEvent(
                    user.getEmail(),
                    user.getRole().name(),
                    "SESSION",
                    String.valueOf(user.getUserId()),
                    "SESSION_REVOKED_CONCURRENT_LOGIN",
                    null,
                    Map.of("revokedSessions", refreshIssue.getRevokedSessions()),
                    httpRequest.getRemoteAddr(),
                    httpRequest.getHeader("User-Agent"),
                    "Concurrent login guard");
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        rateLimiterService.assertAllowed("login:" + request.getIdentifier(), 5, 60);
        User user = authService.login(request);
        String accessToken = authService.generateAccessTokenForUser(user);
        RefreshTokenService.IssueRefreshTokenResult refreshIssue = refreshTokenService
                .issueRefreshTokenWithSessionGuard(
                        user,
                        httpRequest.getRemoteAddr(),
                        httpRequest.getHeader("User-Agent"));
        httpResponse.addCookie(buildAccessCookie(accessToken));
        httpResponse.addCookie(buildRefreshCookie(refreshIssue.getRefreshToken()));

        String message = refreshIssue.isConcurrentLoginDetected()
                ? "Login successful. Previous active session was invalidated for security."
                : "Login Successful";

        AuthResponse response = new AuthResponse(message, user.getRole().name(), null);
        response.setUserId(user.getUserId());
        response.setAuthId(user.getAuthId());
        applyConcurrentLoginMetadata(response, refreshIssue, user, httpRequest);
        auditLogService.logEvent(
                user.getEmail(),
                user.getRole().name(),
                "USER",
                String.valueOf(user.getUserId()),
                "LOGIN_SUCCESS",
                null,
                Map.of("role", user.getRole().name(), "authId", authIdValue(user)),
                httpRequest.getRemoteAddr(),
                httpRequest.getHeader("User-Agent"),
                null);
        if (refreshIssue.isConcurrentLoginDetected()) {
            auditLogService.logEvent(
                    user.getEmail(),
                    user.getRole().name(),
                    "SESSION",
                    String.valueOf(user.getUserId()),
                    "SESSION_REVOKED_CONCURRENT_LOGIN",
                    null,
                    Map.of("revokedSessions", refreshIssue.getRevokedSessions()),
                    httpRequest.getRemoteAddr(),
                    httpRequest.getHeader("User-Agent"),
                    "Concurrent login guard");
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, Object>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        rateLimiterService.assertAllowed("forgot-password:" + request.getEmail(), 3, 600);
        passwordResetService.requestReset(request.getEmail());
        // Generic success message: never reveals whether the email is registered.
        return ResponseEntity.ok(Map.of("message", "If an account exists for that email, a password reset link has been sent."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, Object>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        rateLimiterService.assertAllowed("reset-password:" + request.getToken(), 5, 600);
        passwordResetService.resetPassword(request.getToken(), request.getNewPassword());
        return ResponseEntity.ok(Map.of("message", "Password reset successfully. You can now sign in."));
    }

    @PostMapping("/login/instructor")
    public ResponseEntity<AuthResponse> instructorLogin(@Valid @RequestBody RoleLoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        rateLimiterService.assertAllowed("login:instructor:" + request.getAuthId(), 5, 60);
        return roleLogin(request, User.Role.INSTRUCTOR, httpRequest, httpResponse);
    }

    @PostMapping("/login/admin")
    public ResponseEntity<AuthResponse> adminLogin(@Valid @RequestBody RoleLoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        rateLimiterService.assertAllowed("login:admin:" + request.getAuthId(), 5, 60);
        return roleLogin(request, User.Role.ADMIN, httpRequest, httpResponse);
    }

    @PostMapping("/google")
    public ResponseEntity<AuthResponse> googleLogin(@RequestBody GoogleLoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        AuthResponse authResponse = authService.googleLogin(request);
        if (authResponse.getToken() != null) {
            httpResponse.addCookie(buildAccessCookie(authResponse.getToken()));
            String email = jwtUtils.getEmailFromToken(authResponse.getToken());
            User user = authService.loadUserByEmail(email);
            RefreshTokenService.IssueRefreshTokenResult refreshIssue = refreshTokenService
                    .issueRefreshTokenWithSessionGuard(
                            user,
                            httpRequest.getRemoteAddr(),
                            httpRequest.getHeader("User-Agent"));
            httpResponse.addCookie(buildRefreshCookie(refreshIssue.getRefreshToken()));
            authResponse.setAuthId(user.getAuthId());
            authResponse.setToken(null);
            authResponse.setMessage(refreshIssue.isConcurrentLoginDetected()
                    ? "Login successful. Previous active session was invalidated for security."
                    : authResponse.getMessage());
            applyConcurrentLoginMetadata(authResponse, refreshIssue, user, httpRequest);
        }
        return ResponseEntity.ok(authResponse);
    }

    /**
     * Returns the current authenticated user's info based on the access token
     * cookie
     */
    @GetMapping("/me")
    public ResponseEntity<?> me(HttpServletRequest request) {
        String token = extractTokenFromCookies(request);
        if (token == null || !jwtUtils.validateToken(token)) {
            return ResponseEntity.status(401).body(Map.of("message", "Not authenticated"));
        }
        // STU-025: /auth/me is permitAll and reads the cookie itself, so the JWT filter's
        // epoch check never guards it — re-check here or a session replaced by a newer
        // login keeps reading its profile until the 15-min token expires.
        Integer sessionUserId = jwtUtils.getUserIdFromToken(token);
        Long sessionEpoch = jwtUtils.getSessionEpochFromToken(token);
        if (!activeSessionRegistry.isValid(sessionUserId == null ? null : sessionUserId.longValue(), sessionEpoch)) {
            return ResponseEntity.status(401).body(Map.of("message", "Session expired"));
        }
        String email = jwtUtils.getEmailFromToken(token);
        String role = jwtUtils.getRoleFromToken(token);
        Integer userId = jwtUtils.getUserIdFromToken(token);
        String fullName = jwtUtils.getFullNameFromToken(token);
        return ResponseEntity.ok(Map.of("email", email, "role", role, "userId", userId, "fullName", fullName != null ? fullName : ""));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(HttpServletRequest request, HttpServletResponse response) {
        String refreshToken = extractRefreshTokenFromCookies(request);
        if (refreshToken == null) {
            return ResponseEntity.status(401).body(new AuthResponse("Refresh token missing", null, null));
        }
        AuthTokens tokens;
        try {
            tokens = refreshTokenService.rotateAndIssue(
                    refreshToken,
                    request.getRemoteAddr(),
                    request.getHeader("User-Agent"));
        } catch (ResponseStatusException ex) {
            // The session is over (idle timeout, revoked, expired). Drop the cookies so the
            // browser cannot keep replaying an access token that only has minutes left.
            clearCookie(response, "access_token", "/");
            clearCookie(response, "refresh_token", "/assessment/api/auth");
            clearCookie(response, "refresh_token", "/api/auth");
            clearCookie(response, "refresh_token", "/");
            clearCookie(response, "jwt", "/");
            throw ex;
        }
        response.addCookie(buildAccessCookie(tokens.getAccessToken()));
        response.addCookie(buildRefreshCookie(tokens.getRefreshToken()));

        AuthResponse result = new AuthResponse("Refreshed", tokens.getRole(), null);
        result.setUserId(tokens.getUserId());
        auditLogService.logEvent(
                jwtUtils.getEmailFromToken(tokens.getAccessToken()),
                tokens.getRole(),
                "SESSION",
                String.valueOf(tokens.getUserId()),
                "SESSION_REFRESH",
                null,
                Map.of("accessExpiresInMinutes", accessMinutes),
                request.getRemoteAddr(),
                request.getHeader("User-Agent"),
                null);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/sessions")
    public ResponseEntity<?> getActiveSessions(HttpServletRequest request) {
        String token = extractTokenFromCookies(request);
        if (token == null || !jwtUtils.validateToken(token)) {
            return ResponseEntity.status(401).body(Map.of("message", "Not authenticated"));
        }
        Integer sessionUserId = jwtUtils.getUserIdFromToken(token);
        Long sessionEpoch = jwtUtils.getSessionEpochFromToken(token);
        if (!activeSessionRegistry.isValid(sessionUserId == null ? null : sessionUserId.longValue(), sessionEpoch)) {
            return ResponseEntity.status(401).body(Map.of("message", "Session expired"));
        }
        Integer userId = sessionUserId;
        String currentUserAgent = request.getHeader("User-Agent");
        List<Map<String, Object>> sessions = refreshTokenService.getActiveSessions(userId);
        // Mark current session
        for (Map<String, Object> s : sessions) {
            String ua = (String) s.get("userAgent");
            if (ua != null && ua.equals(currentUserAgent)) {
                s.put("isCurrent", true);
            }
        }
        return ResponseEntity.ok(Map.of("sessions", sessions));
    }

    @PostMapping("/sessions/logout-all")
    public ResponseEntity<?> logoutAll(HttpServletRequest request, HttpServletResponse httpResponse) {
        String token = extractTokenFromCookies(request);
        if (token == null || !jwtUtils.validateToken(token)) {
            return ResponseEntity.status(401).body(Map.of("message", "Not authenticated"));
        }
        Integer userId = jwtUtils.getUserIdFromToken(token);
        int revoked = refreshTokenService.revokeAllSessions(userId);
        if (userId != null) {
            activeSessionRegistry.mint(userId.longValue());
        }
        clearCookie(httpResponse, "access_token", "/");
        clearCookie(httpResponse, "refresh_token", "/assessment/api/auth");
        clearCookie(httpResponse, "refresh_token", "/api/auth");
        clearCookie(httpResponse, "refresh_token", "/");
        clearCookie(httpResponse, "jwt", "/");
        return ResponseEntity.ok(Map.of("message", "All sessions logged out", "revoked", revoked));
    }

    /** Clears auth cookies and revokes refresh token */
    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest request, HttpServletResponse httpResponse) {
        String refreshToken = extractRefreshTokenFromCookies(request);
        refreshTokenService.revoke(refreshToken);
        String token = extractTokenFromCookies(request);
        String email = token != null && jwtUtils.validateToken(token) ? jwtUtils.getEmailFromToken(token) : null;
        String role = token != null && jwtUtils.validateToken(token) ? jwtUtils.getRoleFromToken(token) : null;
        Integer userId = token != null && jwtUtils.validateToken(token) ? jwtUtils.getUserIdFromToken(token) : null;
        if (userId != null) {
            activeSessionRegistry.mint(userId.longValue());
        }
        clearCookie(httpResponse, "access_token", "/");
        clearCookie(httpResponse, "refresh_token", "/assessment/api/auth");
        clearCookie(httpResponse, "refresh_token", "/api/auth");
        clearCookie(httpResponse, "refresh_token", "/");
        clearCookie(httpResponse, "jwt", "/");
        auditLogService.logEvent(
                email,
                role,
                "SESSION",
                email,
                "LOGOUT",
                null,
                Map.of("revoked", refreshToken != null),
                request.getRemoteAddr(),
                request.getHeader("User-Agent"),
                null);
        return ResponseEntity.ok(Map.of("message", "Logged out"));
    }

    private String extractTokenFromCookies(HttpServletRequest request) {
        if (request.getCookies() == null)
            return null;
        for (Cookie c : request.getCookies()) {
            if ("access_token".equals(c.getName()))
                return c.getValue();
        }
        for (Cookie c : request.getCookies()) {
            if ("jwt".equals(c.getName()))
                return c.getValue();
        }
        return null;
    }

    private String extractRefreshTokenFromCookies(HttpServletRequest request) {
        if (request.getCookies() == null)
            return null;
        for (Cookie c : request.getCookies()) {
            if ("refresh_token".equals(c.getName()))
                return c.getValue();
        }
        return null;
    }

    private void clearCookie(HttpServletResponse response, String name, String path) {
        Cookie cookie = new Cookie(name, "");
        cookie.setHttpOnly(true);
        cookie.setSecure(cookieSecure);
        cookie.setPath(path);
        cookie.setMaxAge(0);
        if (cookieDomain != null && !cookieDomain.isBlank()) {
            cookie.setDomain(cookieDomain);
        }
        cookie.setAttribute("SameSite", cookieSameSite);
        response.addCookie(cookie);
    }

    private ResponseEntity<AuthResponse> roleLogin(RoleLoginRequest request,
            User.Role role,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        User user = authService.loginByAuthId(request, role);
        String accessToken = authService.generateAccessTokenForUser(user);
        RefreshTokenService.IssueRefreshTokenResult refreshIssue = refreshTokenService
                .issueRefreshTokenWithSessionGuard(
                        user,
                        httpRequest.getRemoteAddr(),
                        httpRequest.getHeader("User-Agent"));

        httpResponse.addCookie(buildAccessCookie(accessToken));
        httpResponse.addCookie(buildRefreshCookie(refreshIssue.getRefreshToken()));

        String message = refreshIssue.isConcurrentLoginDetected()
                ? "Login successful. Previous active session was invalidated for security."
                : "Login Successful";
        AuthResponse response = new AuthResponse(message, user.getRole().name(), null);
        response.setUserId(user.getUserId());
        response.setAuthId(user.getAuthId());
        applyConcurrentLoginMetadata(response, refreshIssue, user, httpRequest);
        auditLogService.logEvent(
                user.getEmail(),
                user.getRole().name(),
                "USER",
                String.valueOf(user.getUserId()),
                "LOGIN_SUCCESS",
                null,
                Map.of("role", user.getRole().name(), "authId", authIdValue(user)),
                httpRequest.getRemoteAddr(),
                httpRequest.getHeader("User-Agent"),
                "Role login");
        if (refreshIssue.isConcurrentLoginDetected()) {
            auditLogService.logEvent(
                    user.getEmail(),
                    user.getRole().name(),
                    "SESSION",
                    String.valueOf(user.getUserId()),
                    "SESSION_REVOKED_CONCURRENT_LOGIN",
                    null,
                    Map.of("revokedSessions", refreshIssue.getRevokedSessions()),
                    httpRequest.getRemoteAddr(),
                    httpRequest.getHeader("User-Agent"),
                    "Concurrent login guard");
        }
        return ResponseEntity.ok(response);
    }

    private void applyConcurrentLoginMetadata(AuthResponse response,
            RefreshTokenService.IssueRefreshTokenResult refreshIssue,
            User user,
            HttpServletRequest request) {
        response.setConcurrentLoginDetected(refreshIssue.isConcurrentLoginDetected());
        response.setRevokedSessions(refreshIssue.getRevokedSessions());

        if (refreshIssue.isConcurrentLoginDetected()) {
            proctoringService.reportConcurrentLoginAttempt(
                    user.getUserId(),
                    request.getRemoteAddr(),
                    request.getHeader("User-Agent"));
        }
    }
}
