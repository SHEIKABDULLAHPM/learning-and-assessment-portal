package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.ProctoringPolicy;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringPolicyRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Cover for the course/level scope helpers that replaced the per-assessment selector
 * on the monitoring subsections.
 *
 * <p>Two properties matter and are pinned here:
 * <ul>
 *   <li><b>narrowing only</b> — a course/level filter intersects the caller's existing
 *       scope (their own assessments, or everything for an admin) and can never add an
 *       assessment to it;</li>
 *   <li><b>a GET writes nothing</b> — the scope policy aggregate reads policy rows as
 *       they are and never persists a default one.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentMonitoringScopeTest {

    private static final String INSTRUCTOR = "owner@example.com";
    private static final String ADMIN = "admin@example.com";

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private ProctoringPolicyRepository proctoringPolicyRepository;
    @Mock private ProctoringSessionRepository proctoringSessionRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.AssessmentResultRepository resultRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.UserRepository userRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private SimpMessagingTemplate messagingTemplate;
    @Mock private ObjectMapper objectMapper;

    @InjectMocks private AssessmentService service;

    @org.junit.jupiter.api.BeforeEach
    void stubJsonWrites() throws Exception {
        // Policy snapshots are serialized for the audit trail; the stub keeps the test
        // independent of a real ObjectMapper.
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
        // The save call is the policy update itself; returning null would make the
        // caller's post-save snapshot read a null policy.
        when(proctoringPolicyRepository.save(any(ProctoringPolicy.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    // ── resolveScopedAssessments ────────────────────────────────────────────

    @Test
    void scopeNarrowsAnInstructorsOwnAssessmentsByCourseAndLevel() {
        Assessment onCourseOneLevelOne = assessment(11L, 1, 42L);
        Assessment onCourseOneLevelTwo = assessment(12L, 1, 43L);
        Assessment onCourseTwo = assessment(13L, 2, 99L);
        mockInstructorScope(List.of(onCourseOneLevelOne, onCourseOneLevelTwo, onCourseTwo));

        assertEquals(
                List.of(11L, 12L),
                ids(service.resolveScopedAssessments(INSTRUCTOR, 1, null)));
        assertEquals(
                List.of(11L),
                ids(service.resolveScopedAssessments(INSTRUCTOR, 1, 42L)));
        assertEquals(
                List.of(13L),
                ids(service.resolveScopedAssessments(INSTRUCTOR, 2, 99L)));
        // A level filter that matches nothing in an otherwise-matching course.
        assertEquals(List.of(), ids(service.resolveScopedAssessments(INSTRUCTOR, 2, 42L)));
        // A level the instructor holds no assessment in narrows to nothing — it must
        // not fall back to "everything".
        assertEquals(List.of(), ids(service.resolveScopedAssessments(INSTRUCTOR, 1, 77L)));
    }

    /** An admin's scope is every assessment; the filter narrows that, not the reverse. */
    @Test
    void scopeForAnAdminStartsFromEveryAssessmentAndThenNarrows() {
        Assessment one = assessment(21L, 1, 42L);
        Assessment two = assessment(22L, 5, 42L);
        mockAdminScope(List.of(one, two));

        assertEquals(List.of(21L, 22L), ids(service.resolveScopedAssessments(ADMIN, null, null)));
        assertEquals(List.of(21L), ids(service.resolveScopedAssessments(ADMIN, 1, null)));
        assertEquals(List.of(), ids(service.resolveScopedAssessments(ADMIN, 9, null)));
    }

    /** No filter = legacy behaviour: the id set is null so callers keep their old path. */
    @Test
    void noFilterMeansNoIntersect() {
        mockInstructorScope(List.of(assessment(31L, 1, 42L)));

        assertNull(service.resolveScopedAssessmentIds(INSTRUCTOR, null, null));
        assertEquals(Set.of(31L), service.resolveScopedAssessmentIds(INSTRUCTOR, 1, null));
    }

    // ── getScopeProctoringPolicy ────────────────────────────────────────────

    @Test
    void scopePolicyReportsTriStateAndTheIdsItCovered() {
        Assessment aiOn = assessment(41L, 1, 42L);
        Assessment aiOff = assessment(42L, 1, 42L);
        mockInstructorScope(List.of(aiOn, aiOff));
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(41L))
                .thenReturn(Optional.of(ProctoringPolicy.builder().aiProctoring(true)
                        .webcamMonitoring(false).screenMonitoring(true).build()));
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(42L))
                .thenReturn(Optional.of(ProctoringPolicy.builder().aiProctoring(false)
                        .webcamMonitoring(false).screenMonitoring(true).build()));

        Map<String, Object> payload = service.getScopeProctoringPolicy(INSTRUCTOR, 1, 42L);

        assertEquals(2, payload.get("assessmentCount"));
        assertEquals(List.of(41L, 42L), payload.get("assessmentIds"));
        assertEquals(1, payload.get("aiOnCount"));
        assertEquals(1, payload.get("aiOffCount"));
        // Three states in one scope: mixed AI (null), webcam off everywhere (FALSE),
        // screen on everywhere (TRUE). A mixed scope must not read as one pole.
        assertNull(payload.get("aiProctoring"));
        assertEquals(Boolean.FALSE, payload.get("webcamMonitoring"));
        assertEquals(Boolean.TRUE, payload.get("screenMonitoring"));
    }

    @Test
    void scopePolicyIsAllOnWhenEveryAssessmentAgrees() {
        Assessment first = assessment(51L, 1, 42L);
        Assessment second = assessment(52L, 1, 42L);
        mockInstructorScope(List.of(first, second));
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(anyLong()))
                .thenReturn(Optional.of(ProctoringPolicy.builder().aiProctoring(true)
                        .webcamMonitoring(true).screenMonitoring(true).build()));

        Map<String, Object> payload = service.getScopeProctoringPolicy(INSTRUCTOR, 1, null);

        assertEquals(Boolean.TRUE, payload.get("aiProctoring"));
        assertEquals(2, payload.get("aiOnCount"));
        assertEquals(0, payload.get("aiOffCount"));
    }

    /** A read must not create the policy row it happens to find missing. */
    @Test
    void scopePolicyReadNeverPersistsADefaultRow() {
        mockInstructorScope(List.of(assessment(61L, 1, 42L)));
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(61L))
                .thenReturn(Optional.empty());

        Map<String, Object> payload = service.getScopeProctoringPolicy(INSTRUCTOR, 1, null);

        // Absent row = the documented default (AI on), reported without being written.
        assertEquals(Boolean.TRUE, payload.get("aiProctoring"));
        verify(proctoringPolicyRepository, never()).save(any(ProctoringPolicy.class));
    }

    // ── updateScopeProctoringPolicy ─────────────────────────────────────────

    /**
     * A mid-exam lock refuses that one assessment and is reported as skipped; the rest
     * of the batch still goes through. Aborting on the first refusal would leave the
     * scope half-applied with no explanation.
     */
    @Test
    void scopeWriteSkipsTheLockedAssessmentAndReportsIt() {
        Assessment locked = assessment(71L, 1, 42L);
        Assessment free = assessment(72L, 1, 42L);
        mockInstructorScope(List.of(locked, free));
        when(assessmentRepository.findById(71L)).thenReturn(Optional.of(locked));
        when(assessmentRepository.findById(72L)).thenReturn(Optional.of(free));
        // Locked = a live session exists for that assessment only.
        when(proctoringSessionRepository.existsByAssessment_AssessmentIdAndStatusIn(
                org.mockito.ArgumentMatchers.eq(71L), any()))
                .thenReturn(true);
        when(proctoringSessionRepository.existsByAssessment_AssessmentIdAndStatusIn(
                org.mockito.ArgumentMatchers.eq(72L), any()))
                .thenReturn(false);
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(anyLong()))
                .thenReturn(Optional.of(ProctoringPolicy.builder().aiProctoring(true).build()));
        when(proctoringSessionRepository
                .findByAssessment_AssessmentIdAndStatusInOrderByStartedAtDesc(anyLong(), any()))
                .thenReturn(List.of());
        Map<String, Object> payload = service.updateScopeProctoringPolicy(
                INSTRUCTOR, 1, 42L,
                policyRequest(false));

        assertEquals(2, payload.get("assessmentCount"));
        assertEquals(1, payload.get("updated"));
        assertEquals(List.of(72L), payload.get("updatedIds"));
        assertEquals(1, payload.get("skipped"));
        List<?> reasons = (List<?>) payload.get("skippedReasons");
        assertEquals(1, reasons.size());
        assertTrue(reasons.get(0).toString().startsWith("71:"), reasons.get(0).toString());
        verify(proctoringPolicyRepository, times(1)).save(any(ProctoringPolicy.class));
        verify(auditLogService, times(1)).logEvent(
                org.mockito.ArgumentMatchers.eq(INSTRUCTOR),
                any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    private void mockInstructorScope(List<Assessment> own) {
        User instructor = User.builder().userId(2).email(INSTRUCTOR).role(User.Role.INSTRUCTOR).build();
        when(authorizationPolicyService.requireUser(INSTRUCTOR)).thenReturn(instructor);
        when(assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(INSTRUCTOR))
                .thenReturn(own);
        when(assessmentRepository.findAllByOrderByScheduledAtDesc())
                .thenReturn(List.of());
    }

    private void mockAdminScope(List<Assessment> all) {
        User admin = User.builder().userId(1).email(ADMIN).role(User.Role.ADMIN).build();
        when(authorizationPolicyService.requireUser(ADMIN)).thenReturn(admin);
        when(assessmentRepository.findAllByOrderByScheduledAtDesc()).thenReturn(all);
    }

    private static Assessment assessment(Long id, Integer courseId, Long levelId) {
        Course course = new Course();
        course.setCourseId(courseId);
        course.setTitle("Course " + courseId);
        CourseLevel level = CourseLevel.builder()
                .levelId(levelId)
                .levelNumber(1)
                .title("Level " + levelId)
                .build();
        return Assessment.builder()
                .assessmentId(id)
                .title("Assessment " + id)
                .course(course)
                .level(level)
                .build();
    }

    private static com.miniprojects.learnandassessportal.dto.ProctoringPolicyRequest policyRequest(
            boolean aiProctoring) {
        com.miniprojects.learnandassessportal.dto.ProctoringPolicyRequest request =
                new com.miniprojects.learnandassessportal.dto.ProctoringPolicyRequest();
        request.setAiProctoring(aiProctoring);
        return request;
    }

    private static List<Long> ids(List<Assessment> assessments) {
        return assessments.stream().map(a -> a.getAssessmentId()).toList();
    }
}
