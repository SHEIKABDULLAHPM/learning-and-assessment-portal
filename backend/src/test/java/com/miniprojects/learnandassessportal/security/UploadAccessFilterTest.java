package com.miniprojects.learnandassessportal.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The filter authorizes from the identity claims JwtAuthenticationFilter publishes
 * as request attributes ({@code lap.authenticatedUserId}/{@code lap.authenticatedRole}),
 * so the authenticated scenarios below set those attributes (the DB lookup was removed).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UploadAccessFilterTest {

    private UploadAccessFilter filter;
    private HttpServletResponse response;
    private FilterChain chain;

    @BeforeEach
    void setUp() throws Exception {
        filter = new UploadAccessFilter();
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
        HttpServletRequest request = get("/uploads/avatars/avatar_7_abc123.png", 7, "STUDENT");

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verify(response, never()).setStatus(403);
    }

    @Test
    void studentCannotReadAnotherStudentsAvatar() throws Exception {
        authenticateAs(role("ROLE_STUDENT"), "student@example.com");
        HttpServletRequest request = get("/uploads/avatars/avatar_8_abc123.png", 7, "STUDENT");

        filter.doFilter(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        verify(response).setStatus(403);
    }

    @Test
    void anSvgUploadIsNeverServed() throws Exception {
        // SVG is a script-capable document type. Serving one from /uploads/ would
        // execute inline script in the app's origin (stored XSS), so it is
        // refused outright — even for an instructor or admin.
        authenticateAs(role("ROLE_INSTRUCTOR"), "instructor@example.com");
        HttpServletRequest request = get("/uploads/courses/course_1_abc123.svg", 2, "INSTRUCTOR");

        filter.doFilter(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        verify(response).setStatus(404);
    }

    @Test
    void anSvgAvatarIsNeverServed() throws Exception {
        authenticateAs(role("ROLE_STUDENT"), "student@example.com");
        HttpServletRequest request = get("/uploads/avatars/avatar_7_abc123.svg", 7, "STUDENT");

        filter.doFilter(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        verify(response).setStatus(404);
    }

    @Test
    void studentCannotReadNonAvatarUpload() throws Exception {
        authenticateAs(role("ROLE_STUDENT"), "student@example.com");
        HttpServletRequest request = get("/uploads/misc/notes.txt", 7, "STUDENT");

        filter.doFilter(request, response, chain);

        verify(chain, never()).doFilter(request, response);
        verify(response).setStatus(403);
    }

    @Test
    void instructorCanReadAnyAvatar() throws Exception {
        authenticateAs(role("ROLE_INSTRUCTOR"), "instructor@example.com");
        HttpServletRequest request = get("/uploads/avatars/avatar_7_abc123.png", 2, "INSTRUCTOR");

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void adminCanReadAnyAvatar() throws Exception {
        authenticateAs(role("ROLE_ADMIN"), "admin@example.com");
        HttpServletRequest request = get("/uploads/avatars/avatar_7_abc123.png", 1, "ADMIN");

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @Test
    void anonymousRequestPassesThroughToSecurityChain() throws Exception {
        // No authentication in the context — the security chain answers 401.
        HttpServletRequest request = get("/uploads/avatars/avatar_7_abc123.png", null, null);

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

    @Test
    void studentWithoutIdentityAttributesPassesThrough() throws Exception {
        // Authenticated but the JWT filter did not publish claims (should not happen
        // in practice) — the filter must not crash; the security chain still applies.
        authenticateAs(role("ROLE_STUDENT"), "student@example.com");
        HttpServletRequest request = get("/uploads/avatars/avatar_7_abc123.png", null, null);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    // ─── Helpers ────────────────────────────────────────────────

    private static HttpServletRequest get(String uri, Integer userId, String role) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getMethod()).thenReturn("GET");
        when(request.getRequestURI()).thenReturn(uri);
        if (userId != null) {
            when(request.getAttribute("lap.authenticatedUserId")).thenReturn(userId);
        }
        if (role != null) {
            when(request.getAttribute("lap.authenticatedRole")).thenReturn(role);
        }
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
}
