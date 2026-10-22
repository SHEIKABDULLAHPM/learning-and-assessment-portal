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

import static org.junit.jupiter.api.Assertions.assertFalse;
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
        controller.getAllAssessmentLogs(null, null, admin());

        verify(proctoringService).getAllAssessmentLogs(isNull(), isNull(), isNull(), eq(ADMIN));
    }

    @Test
    void allSummaryForAdminUsesNullScopeAndKeepsAuditActor() {
        controller.getAllAssessmentSummary(null, null, false, admin());

        verify(proctoringService).getAllAssessmentSummary(isNull(), isNull(), isNull(), eq(ADMIN), eq(false));
    }

    @Test
    void allLogsForInstructorStaysScopedToTheirOwnEmail() {
        controller.getAllAssessmentLogs(null, null, instructor());

        verify(proctoringService).getAllAssessmentLogs(eq(INSTRUCTOR), isNull(), isNull(), eq(INSTRUCTOR));
    }

    @Test
    void allSummaryForInstructorStaysScopedToTheirOwnEmail() {
        controller.getAllAssessmentSummary(null, null, false, instructor());

        verify(proctoringService).getAllAssessmentSummary(eq(INSTRUCTOR), isNull(), isNull(), eq(INSTRUCTOR), eq(false));
    }

    /**
     * The course/level filter replaces the per-assessment selector, so the controller
     * must forward the ids untouched — including for an admin, whose scope stays null.
     * Dropping either id here would silently widen a filtered view back to everything.
     */
    @Test
    void allLogsForwardsCourseAndLevelFilterIds() {
        controller.getAllAssessmentLogs(1, 42L, admin());

        verify(proctoringService).getAllAssessmentLogs(isNull(), eq(1), eq(42L), eq(ADMIN));
    }

    @Test
    void allSummaryForwardsCourseAndLevelFilterIds() {
        controller.getAllAssessmentSummary(7, null, true, instructor());

        verify(proctoringService).getAllAssessmentSummary(eq(INSTRUCTOR), eq(7), isNull(), eq(INSTRUCTOR), eq(true));
    }

    /** Monitor reads take the same filters and map ADMIN to a null scope. */
    @Test
    void monitorForwardsFiltersAndMapsAdminToNullScope() {
        controller.getMonitorSessions(11L, 3, 44L, admin());

        verify(proctoringService).getMonitorSessions(eq(11L), eq(3), eq(44L), isNull());
    }

    /**
     * The separate session-approval surface is gone: there is no pending list and
     * no approve endpoint any more, because attendance is the single source of
     * truth for eligibility.
     */
    @Test
    void thereIsNoPendingOrApproveEndpoint() {
        boolean hasPending = false;
        boolean hasApprove = false;
        for (java.lang.reflect.Method m : ProctoringController.class.getDeclaredMethods()) {
            if ("getPendingSessions".equals(m.getName())) hasPending = true;
            if ("approveSession".equals(m.getName())) hasApprove = true;
        }
        assertFalse(hasPending, "the pending-approval endpoint must be gone");
        assertFalse(hasApprove, "the approve endpoint must be gone");
    }
}
