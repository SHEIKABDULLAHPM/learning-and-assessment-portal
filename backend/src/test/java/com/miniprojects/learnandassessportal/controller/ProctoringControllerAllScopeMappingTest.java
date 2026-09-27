package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.service.ProctoringService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;

/**
 * Guards the role mapping that caused the admin monitoring views to be empty.
 *
 * <p>The regression lived in the controller: it forwarded the caller's email as the
 * ownership scope for every role. An admin owns no assessments, so
 * {@code /proctoring/assessments/all/logs} and {@code .../all/summary} matched zero
 * rows. The controller must map ADMIN to a null scope (system-wide) while keeping the
 * caller's real email as the audit actor, and must leave instructors scoped.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProctoringControllerAllScopeMappingTest {

    private static final String ADMIN = "admin@example.com";
    private static final String INSTRUCTOR = "owner@example.com";

    @Mock private ProctoringService proctoringService;

    @Mock private com.miniprojects.learnandassessportal.service.RateLimiterService rateLimiterService;

    @Mock private com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    @InjectMocks private ProctoringController controller;

    private static UserDetails admin() {
        return new User(ADMIN, "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    private static UserDetails instructor() {
        return new User(INSTRUCTOR, "n/a", List.of(new SimpleGrantedAuthority("ROLE_INSTRUCTOR")));
    }

    @Test
    void allLogsForAdminUsesNullScopeAndKeepsAuditActor() {
        controller.getAllAssessmentLogs(admin());

        verify(proctoringService).getAllAssessmentLogs(isNull(), eq(ADMIN));
    }

    @Test
    void allSummaryForAdminUsesNullScopeAndKeepsAuditActor() {
        controller.getAllAssessmentSummary(admin());

        verify(proctoringService).getAllAssessmentSummary(isNull(), eq(ADMIN));
    }

    @Test
    void allLogsForInstructorStaysScopedToTheirOwnEmail() {
        controller.getAllAssessmentLogs(instructor());

        verify(proctoringService).getAllAssessmentLogs(eq(INSTRUCTOR), eq(INSTRUCTOR));
    }

    @Test
    void allSummaryForInstructorStaysScopedToTheirOwnEmail() {
        controller.getAllAssessmentSummary(instructor());

        verify(proctoringService).getAllAssessmentSummary(eq(INSTRUCTOR), eq(INSTRUCTOR));
    }
}
