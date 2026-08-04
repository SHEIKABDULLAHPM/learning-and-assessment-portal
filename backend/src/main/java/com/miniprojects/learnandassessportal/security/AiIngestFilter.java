package com.miniprojects.learnandassessportal.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class AiIngestFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AiIngestFilter.class);

    private final AiIngestSecurityService aiIngestSecurityService;

    public AiIngestFilter(AiIngestSecurityService aiIngestSecurityService) {
        this.aiIngestSecurityService = aiIngestSecurityService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        if (!HttpMethod.POST.matches(request.getMethod()) ||
                !request.getRequestURI().contains("/api/proctoring/violations/ingest")) {
            filterChain.doFilter(request, response);
            return;
        }

        CachedBodyHttpServletRequest wrapper = new CachedBodyHttpServletRequest(request);
        String rawBody = new String(wrapper.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        String signature = request.getHeader("X-AI-Signature");
        String nonce = request.getHeader("X-AI-Nonce");
        String timestamp = request.getHeader("X-AI-Timestamp");

        try {
            aiIngestSecurityService.validateOrThrow(rawBody, signature, nonce, timestamp);
        } catch (Exception ex) {
            log.warn("AI ingest request rejected: {}", ex.getMessage());
            response.setContentType("application/json");
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.getWriter().write("{\"message\":\"AI ingest authentication failed\"}");
            return;
        }

        setAiEngineAuth();
        filterChain.doFilter(wrapper, response);
    }

    private void setAiEngineAuth() {
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken("ai-engine", null,
                        List.of(new SimpleGrantedAuthority("ROLE_AI_ENGINE")));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}