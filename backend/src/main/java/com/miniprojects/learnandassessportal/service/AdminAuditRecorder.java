package com.miniprojects.learnandassessportal.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Records privileged Admin mutations into {@code audit_events} (ADM-03).
 *
 * <p>Every mutating Admin endpoint calls {@link #record} once, after it has decided the
 * mutation is allowed. The write is deferred to {@link TransactionSynchronization#afterCommit()}
 * when a transaction is active, so a mutation that fails to commit never leaves a bogus
 * "it happened" audit row behind. Actor identity and request metadata are taken from the
 * security context / current request, so call sites stay one line and cannot drift.</p>
 *
 * <p>Callers must pass small snapshot objects (maps of the fields that changed) — never an
 * entity holding a password hash. {@link AuditLogService} serialises them to JSON.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AdminAuditRecorder {

    private final AuditLogService auditLogService;

    public void record(String targetType, Object targetId, String action,
                       Object beforeState, Object afterState) {
        record(targetType, targetId, action, beforeState, afterState, null);
    }

    public void record(String targetType, Object targetId, String action,
                       Object beforeState, Object afterState, String justification) {
        String actorEmail = currentActorEmail();
        String actorRole = currentActorRole();
        String ip = currentIp();
        String userAgent = currentUserAgent();
        String target = targetId == null ? null : String.valueOf(targetId);

        Runnable write = () -> {
            try {
                auditLogService.logEvent(actorEmail, actorRole, targetType, target, action,
                        beforeState, afterState, ip, userAgent, justification);
            } catch (RuntimeException ex) {
                // Auditing must never turn an already-committed, successful mutation into a
                // client-visible failure. Log loudly instead: a missing audit row is a gap
                // to investigate, a 500 after a successful write is worse.
                log.error("Failed to write audit event {} on {}#{}", action, targetType, target, ex);
            }
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    write.run();
                }
            });
        } else {
            write.run();
        }
    }

    private static String currentActorEmail() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return "unknown";
        }
        return authentication.getName();
    }

    private static String currentActorRole() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getAuthorities() == null) {
            return null;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a != null && a.startsWith("ROLE_"))
                .map(a -> a.substring("ROLE_".length()))
                .collect(Collectors.joining(","));
    }

    private static HttpServletRequest currentRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            return servletAttributes.getRequest();
        }
        return null;
    }

    private static String currentIp() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return null;
        }
        // Respect the proxy header nginx sets; fall back to the socket address.
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return Arrays.stream(forwarded.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .findFirst()
                    .orElse(request.getRemoteAddr());
        }
        return request.getRemoteAddr();
    }

    private static String currentUserAgent() {
        HttpServletRequest request = currentRequest();
        return request == null ? null : request.getHeader("User-Agent");
    }
}
