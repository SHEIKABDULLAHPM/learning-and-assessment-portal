package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringPolicyRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Two student-module defects found by the fresh audit.
 *
 * <ul>
 *   <li><b>F-1 — answers outside the drawn paper were accepted.</b> The exam view, the
 *       scoring denominator and the frozen question set all agree on the same draw, but
 *       the answer write paths ({@code runCode}, {@code submitCode},
 *       {@code saveMcqAnswer}, {@code saveScriptAnswer}) only verified that the question
 *       belonged to the <em>assessment</em>. On a paper that draws a subset (an
 *       assessment-level "questions per attempt", or a per-section count) a student could
 *       answer an un-drawn question; on the flat/legacy scoring path every submission's
 *       marks are summed into the numerator while the denominator stays the drawn set, so
 *       an un-drawn correct answer could inflate the percentage.</li>
 *   <li><b>F-2 — the CSV export bypassed the publication gate.</b> {@code getResult}
 *       returns 403 for a MANUAL result the instructor has not yet adjudicated, and the
 *       result-status endpoint redacts it, but {@code exportResultsCsv} handed the same
 *       score back to the student through the download.</li>
 * </ul>
 *
 * <p>The fix must be a strict no-op for papers that present the whole bank: every
 * question is a member of the draw, so the guard passes and existing behaviour is
 * unchanged.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentQuestionDrawEnforcementTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Integer STUDENT_ID = 5210;

    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentSectionRepository assessmentSectionRepository;
    @Mock private ProctoringPolicyRepository proctoringPolicyRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks private AssessmentService service;

    private Assessment assessment;

    @BeforeEach
    void setUp() {
        assessment = Assessment.builder()
                .assessmentId(ASSESSMENT_ID)
                .title("Final Assessment")
                .passMarks(50)
                .resultVisibility(Assessment.ResultVisibility.MANUAL)
                .build();
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(any()))
                .thenReturn(Optional.empty());
        when(assessmentSectionRepository.findByAssessment_AssessmentIdOrderByDisplayOrderAsc(any()))
                .thenReturn(List.of());
        when(attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(any(), any()))
                .thenReturn(Optional.empty());
    }

    private static AssessmentQuestion question(long id, Assessment owner) {
        return AssessmentQuestion.builder()
                .questionId(id)
                .assessment(owner)
                .title("Q" + id)
                .marks(10)
                .difficulty(AssessmentQuestion.Difficulty.EASY)
                .build();
    }

    /**
     * The frozen paper is authoritative: an answer for a question the student was never
     * served is refused before any submission row is written.
     */
    @Test
    void frozenPaperRejectsAQuestionTheStudentWasNotServed() {
        AssessmentQuestion outside = question(3L, assessment);
        when(questionRepository.findById(3L)).thenReturn(Optional.of(outside));
        AssessmentAttempt attempt = AssessmentAttempt.builder()
                .attemptId(77L)
                .assessment(assessment)
                .questionSetJson("{\"sections\":[{\"sectionId\":null,\"questionIds\":[1,2]}]}")
                .build();
        when(attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(ASSESSMENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(attempt));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.saveMcqAnswer(ASSESSMENT_ID, 3L, STUDENT_ID, "A"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertNotNull(ex.getReason());
        assertTrue(ex.getReason().contains("not part of your question paper"), ex.getReason());
        verify(submissionRepository, never()).save(any());
    }

    /** A question that IS in the frozen paper passes the same guard. */
    @Test
    void frozenPaperAllowsAQuestionTheStudentWasServed() {
        AssessmentQuestion inside = question(1L, assessment);
        when(questionRepository.findById(1L)).thenReturn(Optional.of(inside));
        AssessmentAttempt attempt = AssessmentAttempt.builder()
                .attemptId(77L)
                .assessment(assessment)
                .questionSetJson("{\"sections\":[{\"sectionId\":null,\"questionIds\":[1,2]}]}")
                .build();
        when(attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(ASSESSMENT_ID, STUDENT_ID))
                .thenReturn(Optional.of(attempt));

        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(
                service, "assertQuestionInAssignedDraw", assessment, STUDENT_ID, inside));
    }

    /**
     * A subset draw (assessment-level "questions per attempt") restricts which questions
     * are answerable: the drawn member passes, its complement is refused.
     */
    @Test
    void subsetDrawRejectsAQuestionOutsideTheDraw() {
        AssessmentQuestion first = question(11L, assessment);
        AssessmentQuestion second = question(12L, assessment);
        assessment.setQuestionCount(1);
        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID))
                .thenReturn(List.of(first, second));

        Boolean restricted = ReflectionTestUtils.invokeMethod(service, "drawRestrictedToSubset", assessment);
        assertEquals(Boolean.TRUE, restricted);

        @SuppressWarnings("unchecked")
        List<AssessmentQuestion> draw = ReflectionTestUtils.invokeMethod(
                service, "readOnlyAssignedQuestions", assessment, null);
        assertNotNull(draw);
        assertEquals(1, draw.size());
        long drawnId = draw.get(0).getQuestionId();
        AssessmentQuestion outside = drawnId == 11L ? second : first;

        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(
                service, "assertQuestionInAssignedDraw", assessment, STUDENT_ID, draw.get(0)));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> ReflectionTestUtils.invokeMethod(
                        service, "assertQuestionInAssignedDraw", assessment, STUDENT_ID, outside));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    /**
     * A whole-bank paper is NOT restricted: the guard must be a strict no-op so a working
     * paper's behaviour cannot change.
     */
    @Test
    void wholeBankPaperIsNotRestricted() {
        Assessment wholeBank = Assessment.builder()
                .assessmentId(5002L)
                .title("Whole bank")
                .passMarks(50)
                .resultVisibility(Assessment.ResultVisibility.IMMEDIATE)
                .build();
        AssessmentQuestion first = question(21L, wholeBank);
        AssessmentQuestion second = question(22L, wholeBank);
        when(assessmentRepository.findById(5002L)).thenReturn(Optional.of(wholeBank));
        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(5002L))
                .thenReturn(List.of(first, second));

        Boolean restricted = ReflectionTestUtils.invokeMethod(service, "drawRestrictedToSubset", wholeBank);
        assertEquals(Boolean.FALSE, restricted);

        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(
                service, "assertQuestionInAssignedDraw", wholeBank, STUDENT_ID, first));
        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(
                service, "assertQuestionInAssignedDraw", wholeBank, STUDENT_ID, second));
    }

    // ------------------------------------------------------------------
    // F-2 — the CSV export must honour the same publication gate as the result page.
    // ------------------------------------------------------------------

    private User student() {
        return User.builder().userId(STUDENT_ID).email("s@x.in")
                .fullName("Student One").role(User.Role.STUDENT).build();
    }

    private User instructor() {
        return User.builder().userId(2).email("owner@example.com")
                .fullName("Owner").role(User.Role.INSTRUCTOR).build();
    }

    private AssessmentResult result(boolean published) {
        return AssessmentResult.builder()
                .resultId(1L)
                .assessment(assessment)
                .student(student())
                .attemptNumber(1)
                .totalScore(10.0)
                .maxScore(20.0)
                .percentage(50.0)
                .published(published)
                .reviewStatus(AssessmentResult.ReviewStatus.PENDING)
                .build();
    }

    @Test
    void studentCsvExportIsRefusedWhileTheManualResultIsUnpublished() {
        when(userRepository.findByEmail("s@x.in")).thenReturn(Optional.of(student()));
        when(resultRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(ASSESSMENT_ID, STUDENT_ID))
                .thenReturn(List.of(result(false)));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.exportResultsCsv(ASSESSMENT_ID, "s@x.in", STUDENT_ID));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertNotNull(ex.getReason());
        assertTrue(ex.getReason().toLowerCase().contains("not been published"), ex.getReason());
    }

    @Test
    void studentCsvExportWorksOnceTheManualResultIsPublished() {
        when(userRepository.findByEmail("s@x.in")).thenReturn(Optional.of(student()));
        when(resultRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(ASSESSMENT_ID, STUDENT_ID))
                .thenReturn(List.of(result(true)));

        String csv = service.exportResultsCsv(ASSESSMENT_ID, "s@x.in", STUDENT_ID);

        assertNotNull(csv);
        assertTrue(csv.contains("Percentage"), csv);
        assertTrue(csv.contains("Student One"), csv);
    }

    /** Staff are the ones who adjudicate: their export must keep showing unpublished rows. */
    @Test
    void staffCsvExportKeepsUnpublishedRows() {
        when(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(instructor()));
        when(resultRepository.findByAssessment_AssessmentIdOrderByPercentageDesc(ASSESSMENT_ID))
                .thenReturn(List.of(result(false)));

        String csv = service.exportResultsCsv(ASSESSMENT_ID, "owner@example.com", null);

        assertNotNull(csv);
        assertTrue(csv.contains("Percentage"), csv);
        assertFalse(csv.isBlank());
    }
}
