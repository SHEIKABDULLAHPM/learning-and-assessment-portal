package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AuthResponse;
import com.miniprojects.learnandassessportal.dto.LoginRequest;
import com.miniprojects.learnandassessportal.dto.RoleLoginRequest;
import com.miniprojects.learnandassessportal.dto.RegisterRequest;
import com.miniprojects.learnandassessportal.dto.GoogleLoginRequest;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.SystemSettingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;

import com.miniprojects.learnandassessportal.utils.JwtUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;

import java.util.Collections;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private static final String USER_NOT_FOUND = "Invalid credentials";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final SystemSettingRepository systemSettingRepository;
    private final com.miniprojects.learnandassessportal.security.ActiveSessionRegistry activeSessionRegistry;

    @Value("${auth.admin-emails:}")
    private String adminEmails;

    @Value("${auth.admin-domains:}")
    private String adminDomains;

    /**
     * Domain-wide admin promotion is opt-in. See {@link #isAdminEmail(String)}.
     */
    @Value("${auth.admin-domain-auto-promotion:false}")
    private boolean adminDomainAutoPromotion;

    @Value("${google.client-id:}")
    private String googleClientId;

    @Value("${auth.login-allowed-domains:@bitsathy.ac.in}")
    private String loginAllowedDomains;

    private boolean isSelfRegistrationEnabled() {
        return systemSettingRepository.findById(1)
                .map(s -> s.getEnableSelfRegistration())
                .orElse(true);
    }

    private boolean isGoogleAuthEnabled() {
        return systemSettingRepository.findById(1)
                .map(s -> s.getEnableGoogleAuth())
                .orElse(false);
    }

    public User register(RegisterRequest request) {
        if (!isSelfRegistrationEnabled()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Self registration is currently disabled");
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already in use");
        }

        String password = request.getPassword();
        if (password == null || password.length() < 8 || !password.matches(".*[A-Z].*") || !password.matches(".*\\d.*")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Password must be at least 8 characters with at least one uppercase letter and one digit");
        }

        User user = new User();
        user.setFullName(request.getFullName());
        user.setEmail(request.getEmail());
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        User.Role role = determineRoleForNewUser(request.getEmail());
        user.setRole(role);
        user.setAuthId("TEMP_" + System.currentTimeMillis() + "_" + java.util.UUID.randomUUID());

        User saved = userRepository.save(user);
        saved.setAuthId(role.name() + saved.getUserId());
        saved = userRepository.save(saved);
        return saved;
    }

    public User login(LoginRequest request) {
        User user = resolveUserByIdentifier(request.getIdentifier())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, USER_NOT_FOUND));

        assertActive(user);

        validatePassword(request.getPassword(), user.getPasswordHash());

        // Keep persisted role assignment and only auto-promote to ADMIN when configured.
        if (shouldAutoPromoteToAdmin(user.getEmail(), user.getRole())) {
            user.setRole(User.Role.ADMIN);
            userRepository.save(user);
        }

        return user;
    }

    public User loginByAuthId(RoleLoginRequest request, User.Role requiredRole) {
        User user = userRepository.findByAuthId(request.getAuthId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, USER_NOT_FOUND));

        assertActive(user);

        validatePassword(request.getPassword(), user.getPasswordHash());

        if (requiredRole != null && user.getRole() != requiredRole) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied for this role");
        }

        return user;
    }

    /**
     * Resolves the login identifier: an email address (contains '@') is looked
     * up by email; otherwise it is treated as a username (the user's authId).
     */
    public Optional<User> resolveUserByIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return Optional.empty();
        }
        String trimmed = identifier.trim();
        if (trimmed.contains("@")) {
            return userRepository.findByEmail(trimmed);
        }
        Optional<User> byAuthId = userRepository.findByAuthId(trimmed);
        if (byAuthId.isPresent()) {
            return byAuthId;
        }
        // Tolerate casing differences in the authId prefix (e.g. "student1").
        return userRepository.findByAuthId(trimmed.toUpperCase());
    }

    public String generateAccessTokenForUser(User user) {
        long epoch = activeSessionRegistry.mint(user.getUserId().longValue());
        return jwtUtils.generateAccessToken(user, epoch);
    }

    public User loadUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, USER_NOT_FOUND));
    }

    public AuthResponse googleLogin(GoogleLoginRequest request) {
        try {
            if (request == null || request.getToken() == null || request.getToken().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Google token is required");
            }

            if (!isGoogleAuthEnabled()) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Google authentication is currently disabled");
            }

            if (googleClientId == null || googleClientId.isBlank()) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google login is not configured");
            }

            GoogleIdTokenVerifier verifier =
                    new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), new GsonFactory())
                        .setAudience(Collections.singletonList(googleClientId))
                            .build();

            GoogleIdToken idToken = verifier.verify(request.getToken());

            if (idToken != null) {
                GoogleIdToken.Payload payload = idToken.getPayload();
                // Google email addresses are case-insensitive; normalize so the
                // domain check, DB lookup, and new-user creation all agree.
                String rawEmail = payload.getEmail();
                String email = rawEmail == null ? null : rawEmail.trim().toLowerCase(java.util.Locale.ROOT);
                String name = (String) payload.get("name");

                if (email == null || email.isBlank() || !Boolean.TRUE.equals(payload.getEmailVerified())) {
                    throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google account email is not verified");
                }

                if (!isAllowedLoginDomain(email)) {
                    log.warn("Google login rejected for non-permitted domain email={}", email);
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "Only @bitsathy.ac.in Google accounts are allowed to sign in");
                }

                User user = userRepository.findByEmail(email).orElse(null);

                if (user == null) {
                    if (!isSelfRegistrationEnabled()) {
                        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                                "Self registration is currently disabled");
                    }
                    user = new User();
                    user.setEmail(email);
                    // auth_id and full_name are NOT NULL columns — mirror the
                    // register() pattern (temp authId, then canonical ROLE{userId})
                    // so the first insert never violates the NOT NULL/unique keys,
                    // and fall back to the email local-part if Google omits the name.
                    String displayName = (name == null || name.isBlank())
                            ? email.substring(0, email.indexOf('@'))
                            : name;
                    user.setFullName(displayName);
                    user.setRole(determineRoleForNewUser(email));
                    user.setPasswordHash(
                            passwordEncoder.encode(UUID.randomUUID().toString())
                    );
                    user.setAuthId("TEMP_" + System.currentTimeMillis() + "_" + UUID.randomUUID());
                    User saved = userRepository.save(user);
                    saved.setAuthId(user.getRole().name() + saved.getUserId());
                    user = userRepository.save(saved);
                } else {
                    assertActive(user);
                    if (shouldAutoPromoteToAdmin(email, user.getRole())) {
                        user.setRole(User.Role.ADMIN);
                        userRepository.save(user);
                    }
                }

                String token = jwtUtils.generateAccessToken(user, activeSessionRegistry.mint(user.getUserId().longValue()));
                AuthResponse response = new AuthResponse("Login Successful", user.getRole().name(), token);
                response.setUserId(user.getUserId());
                return response;

            } else {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Google token");
            }

        } catch (ResponseStatusException e) {
            throw e;
        } catch (java.io.IOException e) {
            // verify() reaches out to https://www.googleapis.com/oauth2/v3/certs to
            // fetch Google's signing keys; this fires when the server has no route
            // to Google (no internet egress / DNS / proxy).
            log.error("Google login failed: could not reach Google to verify the ID token (clientId={})", googleClientId, e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Google login failed: the server could not verify the token with Google. Check the server's internet access and try again.", e);
        } catch (Exception e) {
            log.error("Google login failed: unexpected error during Google sign-in (clientId={})", googleClientId, e);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Google login failed: could not complete sign-in. Please try again.", e);
        }
    }

    private User.Role determineRoleForNewUser(String email) {
        if (email == null) {
            return User.Role.STUDENT;
        }

        String normalized = email.trim().toLowerCase();

        if (isAdminEmail(normalized)) {
            return User.Role.ADMIN;
        }

        return User.Role.STUDENT;
    }

    private boolean shouldAutoPromoteToAdmin(String email, User.Role currentRole) {
        return currentRole != User.Role.ADMIN && email != null && isAdminEmail(email.trim().toLowerCase());
    }

    private boolean isAllowedLoginDomain(String email) {
        Set<String> allowedDomains = parseCsvToSet(loginAllowedDomains);
        if (allowedDomains.isEmpty()) {
            return false;
        }
        for (String domain : allowedDomains) {
            String normalizedDomain = domain.startsWith("@") ? domain : "@" + domain;
            if (email.endsWith(normalizedDomain)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether an address is entitled to ADMIN.
     *
     * <p>{@code auth.admin-emails} lists individual accounts and is always
     * honoured. {@code auth.admin-domains} grants ADMIN to <em>every</em>
     * address at a domain, which is only safe when whoever controls that domain
     * is trusted to control the admin console — self-registration means anyone
     * who can receive mail there (an entire student cohort, for example) would
     * otherwise grant themselves ADMIN simply by signing up. It is therefore
     * gated behind {@code auth.admin-domain-auto-promotion} (default
     * {@code false}); with the flag off a populated domain list is inert and
     * logged once at startup instead of silently handing out admin.</p>
     */
    boolean isAdminEmail(String email) {
        Set<String> explicitAdminEmails = parseCsvToSet(adminEmails);
        if (explicitAdminEmails.contains(email)) {
            return true;
        }

        if (!adminDomainAutoPromotion) {
            return false;
        }

        Set<String> adminDomainSet = parseCsvToSet(adminDomains);
        for (String domain : adminDomainSet) {
            String normalizedDomain = domain.startsWith("@") ? domain : "@" + domain;
            if (email.endsWith(normalizedDomain)) {
                return true;
            }
        }
        return false;
    }

    @jakarta.annotation.PostConstruct
    void warnAboutInertAdminDomains() {
        Set<String> domains = parseCsvToSet(adminDomains);
        if (domains.isEmpty()) {
            return;
        }
        if (adminDomainAutoPromotion) {
            log.warn("auth.admin-domains={} is active: every self-registered account at {} becomes ADMIN. "
                    + "Unset auth.admin-domain-auto-promotion unless that whole domain is trusted.",
                    domains, domains);
        } else {
            log.warn("auth.admin-domains={} is configured but INERT: domain-wide admin promotion is disabled "
                    + "(auth.admin-domain-auto-promotion=false). Use auth.admin-emails to grant ADMIN explicitly.",
                    domains);
        }
    }

    private Set<String> parseCsvToSet(String value) {
        Set<String> result = new HashSet<>();
        if (value == null || value.isBlank()) {
            return result;
        }

        String[] parts = value.split(",");
        for (String part : parts) {
            String candidate = part == null ? "" : part.trim().toLowerCase();
            if (!candidate.isEmpty()) {
                result.add(candidate);
            }
        }
        return result;
    }

    private void assertActive(User user) {
        if (user.getAccountStatus() != User.AccountStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is inactive or suspended");
        }
    }

    private void validatePassword(String rawPassword, String encodedPassword) {
        if (!passwordEncoder.matches(rawPassword, encodedPassword)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
    }
}
