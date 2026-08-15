package com.miniprojects.learnandassessportal.security;

import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UploadAccessFilterTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UploadAccessFilter filter;

    private HttpServletResponse response;
    private FilterChain chain;

    @BeforeEach
    void setUp() throws Exception {
        response = mock(HttpServletResponse.class);
        when(response.getWriter()).thenReturn(new PrintWriter(new StringWriter()));
        chain = mock(FilterChain.class);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void studentCanReadOwnAvatar() throws Exception {
        authenticateAs(role("ROLE_STUDENT"), "student@example.com");
        when(userRepository.findByEmail("student@example.com"))
                .thenReturn(Optional.of(user(7, User.Role.STUDENT)));

        HttpServletRequest request = get("/uploads/avatars/avatar_7_abc123.png");

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verify(response, never()).setStatus(403);
    }

    @Test
    void studentCannotReadAnotherStudentsAvatar() throws Exception {
        authenticateAs(role("ROLE_STUDENT"), "student@example.com");
        when(userRepository.findByEmail("student@example.com"))
                .thenReturn(Optional.of(user(7, User.Role.STUDENT)));

        HttpServletRequest request = get("/uploads/avatars/avatar_8_abc123.png");

        filter.doFilter(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        verify(response).setStatus(403);
    }

    @Test
    void studentCannotReadNonAvatarUpload() throws Exception {
        authenticateAs(role("ROLE_STUDENT"), "student@example.com");
        when(userRepository.findByEmail("student@example.com"))
                .thenReturn(Optional.of(user(7, User.Role.STUDENT)));

        HttpServletRequest request = get("/uploads/misc/notes.txt");

        filter.doFilter(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        verify(response).setStatus(403);
    }

    @Test
    void instructorCanReadAnyAvatar() throws Exception {
        authenticateAs(role("ROLE_INSTRUCTOR"), "instructor@example.com");
        when(userRepository.findByEmail("instructor@example.com"))
                .thenReturn(Optional.of(user(2, User.Role.INSTRUCTOR)));

        HttpServletRequest request = get("/uploads/avatars/avatar_7_abc123.png");

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void adminCanReadAnyAvatar() throws Exception {
        authenticateAs(role("ROLE_ADMIN"), "admin@example.com");
        when(userRepository.findByEmail("admin@example.com"))
                .thenReturn(Optional.of(user(1, User.Role.ADMIN)));

        HttpServletRequest request = get("/uploads/avatars/avatar_7_abc123.png");

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void anonymousRequestPassesThroughToSecurityChain() throws Exception {
        // No authentication in the context — the security chain answers 401.
        HttpServletRequest request = get("/uploads/avatars/avatar_7_abc123.png");

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void nonGetRequestIsNotFiltered() throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getMethod()).thenReturn("POST");
        when(request.getRequestURI()).thenReturn("/uploads/avatars/avatar_7_abc123.png");

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    // ─── Helpers ────────────────────────────────────────────────

    private static HttpServletRequest get(String uri) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getMethod()).thenReturn("GET");
        when(request.getRequestURI()).thenReturn(uri);
        return request;
    }

    private static void authenticateAs(List<SimpleGrantedAuthority> authorities, String email) {
        org.springframework.security.core.userdetails.User principal =
                new org.springframework.security.core.userdetails.User(email, "", authorities);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }

    private static List<SimpleGrantedAuthority> role(String role) {
        return List.of(new SimpleGrantedAuthority(role));
    }

    private static User user(Integer userId, User.Role role) {
        User user = new User();
        user.setUserId(userId);
        user.setEmail("x@example.com");
        user.setRole(role);
        return user;
    }
}
