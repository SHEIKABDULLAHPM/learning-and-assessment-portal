package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.model.AuditEvent;
import com.miniprojects.learnandassessportal.repository.AuditEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class AuditLogService {

    private final AuditEventRepository auditEventRepository;
    private final ObjectMapper objectMapper;

    public AuditLogService(AuditEventRepository auditEventRepository, ObjectMapper objectMapper) {
        this.auditEventRepository = auditEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logEvent(
            String actorEmail,
            String actorRole,
            String targetType,
            String targetId,
            String action,
            Object beforeState,
            Object afterState,
            String ipAddress,
            String userAgent,
            String justification) {
        AuditEvent event = AuditEvent.builder()
                .actorEmail(actorEmail == null ? "unknown" : actorEmail)
                .actorRole(actorRole)
                .targetType(targetType)
                .targetId(targetId)
                .action(action)
                .beforeState(toJson(beforeState))
                .afterState(toJson(afterState))
                .occurredAt(LocalDateTime.now())
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .justification(justification)
                .build();
        auditEventRepository.save(event);
    }

    private String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return String.valueOf(value);
        }
    }
}
