package com.miniprojects.learnandassessportal.config;

import com.miniprojects.learnandassessportal.security.ActiveSessionRegistry;
import com.miniprojects.learnandassessportal.security.PermissionService;
import com.miniprojects.learnandassessportal.security.Permission;
import com.miniprojects.learnandassessportal.utils.JwtUtils;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtils jwtUtils;
    private final PermissionService permissionService;
    private final ActiveSessionRegistry activeSessionRegistry;

    public JwtAuthenticationFilter(JwtUtils jwtUtils, PermissionService permissionService,
            ActiveSessionRegistry activeSessionRegistry) {
        this.jwtUtils = jwtUtils;
        this.permissionService = permissionService;
        this.activeSessionRegistry = activeSessionRegistry;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        // 1. Try cookie first
        String token = extractTokenFromCookies(request);

        // 2. Fallback to Authorization header (for API clients)
        if (token == null) {
            String authHeader = request.getHeader("Authorization");
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                token = authHeader.substring(7);
            }
        }

        if (token != null && jwtUtils.validateToken(token)) {
            String email = jwtUtils.getEmailFromToken(token);
            String role = jwtUtils.getRoleFromToken(token);
            Integer userId = jwtUtils.getUserIdFromToken(token);
            Long sessionEpoch = jwtUtils.getSessionEpochFromToken(token);

            // Single-session enforcement: reject access tokens that belong to a session
            // that has since been replaced by a newer login of the same user.
            if (!activeSessionRegistry.isValid(userId == null ? null : userId.longValue(), sessionEpoch)) {
                filterChain.doFilter(request, response);
                return;
            }

            List<SimpleGrantedAuthority> authorities = new ArrayList<>();
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
            try {
                var roleEnum = com.miniprojects.learnandassessportal.model.User.Role.valueOf(role);
                for (Permission permission : permissionService.resolvePermissions(roleEnum)) {
                    authorities.add(new SimpleGrantedAuthority(permission.name()));
                }
            } catch (Exception ignored) {
                // If role parsing fails, fallback to role-only authorization.
            }

            UserDetails userDetails = new User(
                    email,
                    "",
                    authorities);

            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    userDetails,
                    null,
                    userDetails.getAuthorities());

            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            // Publish identity claims as request attributes so downstream filters
            // (UploadAccessFilter) can authorize without another DB lookup per request.
            request.setAttribute("lap.authenticatedUserId", userId);
            request.setAttribute("lap.authenticatedRole", role);
        }

        filterChain.doFilter(request, response);
    }

    private String extractTokenFromCookies(HttpServletRequest request) {
        if (request.getCookies() == null)
            return null;
        for (Cookie c : request.getCookies()) {
            if ("access_token".equals(c.getName()))
                return c.getValue();
        }
        // Backward-compatible fallback
        for (Cookie c : request.getCookies()) {
            if ("jwt".equals(c.getName()))
                return c.getValue();
        }
        return null;
    }
}
