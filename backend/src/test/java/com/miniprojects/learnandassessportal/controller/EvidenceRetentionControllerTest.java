package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.EvidenceCleanupRunSummary;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.service.AuditLogService;
import com.miniprojects.learnandassessportal.service.EvidenceRetentionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The admin compliance-hold surface. Two contracts matter here:
 *
 * <ul>
 *   <li>a malformed holdUntil is the caller's mistake and must answer 400 with a usable
 *       message - {@code LocalDateTime.parse} throws {@code DateTimeParseException}, which
 *       is a {@code DateTimeException}, NOT an {@code IllegalArgumentException}, so the
 *       handler has to catch both or the value escapes as an unhandled 500;</li>
 *   <li>an unknown session is 404 and never writes.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class EvidenceRetentionControllerTest {

    @Mock private EvidenceRetentionService evidenceRetentionService;
    @Mock private ProctoringSessionRepository proctoringSessionRepository;
    @Mock private AuditLogService auditLogService;

    @InjectMocks private EvidenceRetentionController controller;

    private static ProctoringSession session(String sessionId) {
        ProctoringSession s = new ProctoringSession();
        s.setSessionId(sessionId);
        return s;
    }

    @Test
    void malformedHoldUntilIsABadRequestNotAServerError() {
        when(proctoringSessionRepository.findBySessionId("sess-1"))
                .thenReturn(Optional.of(session("sess-1")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controller.setEvidenceHold("sess-1",
                        Map.of("holdUntil", "not-a-date"), null));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("ISO date-time"), ex.getReason());
        verify(proctoringSessionRepository, never()).save(any());
    }

    @Test
    void holdWithoutPayloadIsRejected() {
        when(proctoringSessionRepository.findBySessionId("sess-1"))
                .thenReturn(Optional.of(session("sess-1")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controller.setEvidenceHold("sess-1", Map.of(), null));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(proctoringSessionRepository, never()).save(any());
    }

    @Test
    void unknownSessionIsNotFound() {
        when(proctoringSessionRepository.findBySessionId("ghost"))
                .thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> controller.setEvidenceHold("ghost",
                        Map.of("holdUntil", "2026-10-20T10:00:00"), null));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(proctoringSessionRepository, never()).save(any());
    }

    @Test
    void aValidHoldIsAppliedAndAudited() {
        when(proctoringSessionRepository.findBySessionId("sess-1"))
                .thenReturn(Optional.of(session("sess-1")));

        ResponseEntity<Map<String, Object>> response = controller.setEvidenceHold(
                "sess-1", Map.of("holdUntil", "2026-10-20T10:00:00"), null);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody().get("holdUntil"));

        ArgumentCaptor<ProctoringSession> captor =
                ArgumentCaptor.forClass(ProctoringSession.class);
        verify(proctoringSessionRepository).save(captor.capture());
        assertEquals(LocalDateTime.of(2026, 10, 20, 10, 0), captor.getValue().getHoldUntil());
        verify(auditLogService).logEvent(any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any());
    }

    @Test
    void clearRemovesTheHold() {
        ProctoringSession held = session("sess-1");
        held.setHoldUntil(LocalDateTime.of(2026, 10, 20, 10, 0));
        when(proctoringSessionRepository.findBySessionId("sess-1"))
                .thenReturn(Optional.of(held));

        ResponseEntity<Map<String, Object>> response =
                controller.setEvidenceHold("sess-1", Map.of("clear", true), null);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNull(response.getBody().get("holdUntil"));
        verify(proctoringSessionRepository).save(held);
        assertNull(held.getHoldUntil());
    }

    @Test
    void aFailedRunIsReportedAsServerErrorWithTheModeIntact() {
        EvidenceCleanupRunSummary failed = EvidenceCleanupRunSummary.builder()
                .mode(EvidenceRetentionService.MODE_FAILED)
                .message("Cleanup failed: boom")
                .build();
        when(evidenceRetentionService.runCleanup(Boolean.FALSE)).thenReturn(failed);

        ResponseEntity<Map<String, Object>> response =
                controller.run(Map.of("dryRun", false), null);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals(EvidenceRetentionService.MODE_FAILED, response.getBody().get("mode"));
    }

    @Test
    void anExecutedRunReturnsOkWithTheSummary() {
        EvidenceCleanupRunSummary done = EvidenceCleanupRunSummary.builder()
                .mode(EvidenceRetentionService.MODE_EXECUTED)
                .deleted(3L).stripped(2L).sessionsPurged(1L)
                .partialWork(Boolean.TRUE)
                .message("Cleanup run completed.")
                .build();
        when(evidenceRetentionService.runCleanup(Boolean.TRUE)).thenReturn(done);

        ResponseEntity<Map<String, Object>> response =
                controller.run(Map.of("dryRun", true), null);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(EvidenceRetentionService.MODE_EXECUTED, response.getBody().get("mode"));
        assertEquals(3L, response.getBody().get("deleted"));
        // The hand-built response map must carry the cap flag, not just the DTO - an
        // operator cannot see a truncated sweep that the API never reports.
        assertEquals(Boolean.TRUE, response.getBody().get("partialWork"));
    }

    @Test
    void statusExposesThePolicyAndTheStandardNotice() {
        EvidenceRetentionService.RetentionPolicy policy =
                new EvidenceRetentionService.RetentionPolicy(true, false, 90, 90, 500);
        when(evidenceRetentionService.resolvePolicy()).thenReturn(policy);
        when(evidenceRetentionService.getLastRun()).thenReturn(null);

        ResponseEntity<Map<String, Object>> response = controller.status();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        Map<String, Object> body = response.getBody();
        assertEquals(Boolean.TRUE, body.get("enabled"));
        assertEquals(Boolean.FALSE, body.get("dryRun"));
        assertEquals(90, body.get("evidenceRetentionDays"));
        assertEquals(90, body.get("logRetentionDays"));
        assertEquals(500, body.get("batch"));
        assertEquals(EvidenceRetentionService.EVIDENCE_NOTICE, body.get("evidenceNotice"));
        assertEquals("NOT_RUN_YET", ((Map<?, ?>) body.get("lastRun")).get("mode"));
    }
}
