package com.miniprojects.learnandassessportal.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ownership/ACL gate for files served under {@code /uploads/**}.
 *
 * Uploaded avatar files are named {@code avatar_{userId}_{uuid}.{ext}} (see
 * {@code ProfileController.uploadAvatar}), so the owner is encoded in the path
 * and no lookup is required. Instructors and admins may read any upload — they
 * display student avatars across monitoring, results, and reports. Students may
 * only read their own files; anything else is denied with 403.
 *
 * The filter runs after {@code JwtAuthenticationFilter} so the principal is
 * populated. Unauthenticated/anonymous requests are passed through so the
 * security chain answers with the usual 401.
 */
@Component
public class UploadAccessFilter extends OncePerRequestFilter {

    private static final Pattern AVATAR_PATH = Pattern.compile(
            "^/uploads/avatars/avatar_(\\d+)_[^/]+\\.(png|jpe?g|gif|webp)$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern COURSE_IMAGE_PATH = Pattern.compile(
            "^/uploads/courses/course_(\\d+)_[^/]+\\.(png|jpe?g|gif|webp)$",
            Pattern.CASE_INSENSITIVE);

    public UploadAccessFilter() {
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"GET".equalsIgnoreCase(request.getMethod())
                || !request.getRequestURI().startsWith("/uploads/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        // Anonymous principal is the String "anonymousUser"; unauthenticated
        // requests flow through so Spring Security produces the standard 401.
        if (authentication == null || !authentication.isAuthenticated()
                || authentication.getPrincipal() instanceof String) {
            filterChain.doFilter(request, response);
            return;
        }
        // JwtAuthenticationFilter publishes the identity claims as request
        // attributes, avoiding a DB lookup per /uploads/... request.
        Object roleObj = request.getAttribute("lap.authenticatedRole");
        Object userIdObj = request.getAttribute("lap.authenticatedUserId");
        if (roleObj == null || userIdObj == null) {
            filterChain.doFilter(request, response);
            return;
        }
        String role = String.valueOf(roleObj);
        String uri = request.getRequestURI();

        // Defense in depth: never serve a script-capable document type from the
        // upload tree. SVG is an XML document that can carry <script>, so an
        // SVG under /uploads/ would execute inline script in the app's origin
        // (stored XSS). The upload endpoints already reject SVG; this guard
        // also covers files that predate that rule or arrive by other means.
        if (uri.toLowerCase().endsWith(".svg")) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"message\":\"Not found\"}");
            return;
        }

        // Course images are public to all authenticated users (students browse
        // courses, instructors manage them, admins oversee everything).
        if (COURSE_IMAGE_PATH.matcher(uri).matches()) {
            filterChain.doFilter(request, response);
            return;
        }

        // Instructors and admins need to view any student's avatar.
        if ("INSTRUCTOR".equals(role) || "ADMIN".equals(role)) {
            filterChain.doFilter(request, response);
            return;
        }
        Matcher matcher = AVATAR_PATH.matcher(uri);
        if (matcher.matches() && matcher.group(1).equals(String.valueOf(userIdObj))) {
            filterChain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"message\":\"You do not have permission to access this file\"}");
    }
}
