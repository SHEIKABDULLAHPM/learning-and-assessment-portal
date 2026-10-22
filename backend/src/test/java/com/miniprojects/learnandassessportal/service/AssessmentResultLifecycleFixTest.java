package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.AssessmentResultResponse;
import com.miniprojects.learnandassessportal.dto.CreateAssessmentRequest;
import com.miniprojects.learnandassessportal.dto.StudentResultStatusResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringPolicyRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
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
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The result-lifecycle defects found by the §26 audit.
 *
 * <ul>
 *   <li><b>B2</b> — finishing a TERMINATED attempt returned {@code null}, which the
 *       controller turned into <b>HTTP 200 with an empty body</b>. The student saw a
 *       success toast and then a "Result Not Found" page. It must be a clear 409.</li>
 *   <li><b>B4</b> — the instructor's configured section {@code maxMarks} never reached
 *       the scorer, so a section declared as worth 50 was graded against the drawn
 *       sum (40) instead.</li>
 *   <li><b>B6</b> — {@code publishStudentResult} had no {@code final_status} guard and
 *       could publish an un-adjudicated PENDING result, handing the student a raw
 *       auto-score as if it were a decision.</li>
 *   <li><b>Stuck PENDING</b> — flipping Manual Correction to Immediate while a verdict
 *       was pending orphaned that result forever.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentResultLifecycleFixTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Integer STUDENT_ID = 5210;
    private static final String INSTRUCTOR_EMAIL = "owner@example.com";

    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private ProctoringPolicyRepository proctoringPolicyRepository;
    @Mock private ProctoringSessionRepository proctoringSessionRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks private AssessmentService service;

    private Assessment assessment;
    private User student;

    @BeforeEach
    void setUp() {
        student = User.builder().userId(STUDENT_ID).email("s@x.in").role(User.Role.STUDENT).build();
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Final")
                .passMarks(50).resultVisibility(Assessment.ResultVisibility.MANUAL)
                .attemptLimit(3).build();
        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(ASSESSMENT_ID)).thenReturn(Optional.empty());
    }

    /** A section whose declared maximum (50) differs from the drawn sum (2 x 20 = 40). */
    private void givenTwoQuestionsInASectionWorth50() {
        AssessmentSection declared = AssessmentSection.builder().sectionId(9L).assessment(assessment)
                .title("Declared").displayOrder(1).maxMarks(50.0d).build();
        List<AssessmentQuestion> bank = new ArrayList<>();
        bank.add(AssessmentQuestion.builder().questionId(1L).assessment(assessment)
                .title("C1").marks(20).difficulty(AssessmentQuestion.Difficulty.EASY)
                .section(declared).build());
        bank.add(AssessmentQuestion.builder().questionId(2L).assessment(assessment)
                .title("C2").marks(20).difficulty(AssessmentQuestion.Difficulty.EASY)
                .section(declared).build());
        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID)).thenReturn(bank);
        when(questionRepository.findByQuestionIdInAndAssessment_AssessmentId(anyList(), eq(ASSESSMENT_ID))).thenReturn(bank);
    }

    // ── B2: finishing a terminated attempt ───────────────────────────────────

    @Test
    void finishingATerminatedAttemptIsRefusedWithAClearConflict() {
        AssessmentAttempt terminated = AssessmentAttempt.builder().attemptId(900L).assessment(assessment)
                .student(student).attemptNumber(2)
                .status(AssessmentAttempt.AttemptStatus.TERMINATED).build();
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                ASSESSMENT_ID, STUDENT_ID)).thenReturn(Optional.of(terminated));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.finishAssessment(ASSESSMENT_ID, STUDENT_ID));

        // The old behaviour returned null, which the controller emitted as
        // HTTP 200 with an EMPTY BODY.
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason().contains("terminated"), ex.getReason());
    }

    // ── B4: the configured section maximum is honoured ───────────────────────

    @Test
    void aSectionsConfiguredMaximumIsTheDenominator() {
        givenTwoQuestionsInASectionWorth50();
        assessment.setResultVisibility(Assessment.ResultVisibility.IMMEDIATE);

        AssessmentAttempt attempt = AssessmentAttempt.builder().attemptId(901L).assessment(assessment)
                .student(student).attemptNumber(1).status(AssessmentAttempt.AttemptStatus.COMPLETED)
                .questionSetJson("{\"sections\":[{\"sectionId\":9,\"questionIds\":[1,2]}]}").build();
        when(attemptRepository.findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                ASSESSMENT_ID, STUDENT_ID)).thenReturn(List.of(attempt));
        when(resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                ASSESSMENT_ID, STUDENT_ID)).thenReturn(Optional.of(
                        AssessmentResult.builder().resultId(70L).assessment(assessment).student(student)
                                .attempt(attempt).attemptNumber(1).percentage(80.0d)
                                .totalScore(80.0d).maxScore(100.0d)
                                .finalStatus(AssessmentResult.FinalStatus.CLEARED).published(true).build()));

        StudentResultStatusResponse status = service.getStudentResultStatus(ASSESSMENT_ID, STUDENT_ID);

        List<AssessmentResultResponse.SectionResult> sections = status.getSectionResults();
        assertNotNull(sections);
        assertEquals(1, sections.size());
        assertEquals(50.0d, sections.get(0).getMaxMarks(), 0.001,
                "the instructor's configured section maximum must be the denominator");
        assertEquals("CONFIGURED", sections.get(0).getMaxMarksSource());
    }

    // ── B6: a PENDING result must not be publishable ─────────────────────────

    @Test
    void aPendingResultCannotBePublishedWithoutAVerdict() {
        AssessmentResult pending = AssessmentResult.builder().resultId(55L).assessment(assessment)
                .student(student).attemptNumber(1)
                .finalStatus(AssessmentResult.FinalStatus.PENDING).published(false).build();
        when(resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                ASSESSMENT_ID, STUDENT_ID)).thenReturn(Optional.of(pending));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.publishStudentResult(ASSESSMENT_ID, STUDENT_ID, true, INSTRUCTOR_EMAIL));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason().contains("verdict"), ex.getReason());
        verify(resultRepository, never()).save(any(AssessmentResult.class));
    }

    @Test
    void aDecidedResultCanStillBeUnpublished() {
        AssessmentResult decided = AssessmentResult.builder().resultId(56L).assessment(assessment)
                .student(student).attemptNumber(1)
                .finalStatus(AssessmentResult.FinalStatus.CLEARED).published(true).build();
        when(resultRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                ASSESSMENT_ID, STUDENT_ID)).thenReturn(Optional.of(decided));
        when(resultRepository.save(any(AssessmentResult.class))).thenAnswer(inv -> inv.getArgument(0));

        AssessmentResult out = service.publishStudentResult(ASSESSMENT_ID, STUDENT_ID, false, INSTRUCTOR_EMAIL);

        assertNotNull(out);
        assertEquals(Boolean.FALSE, out.getPublished());
    }

    // ── the stuck-PENDING path ──────────────────────────────────────────────

    @Test
    void switchingAwayFromManualCorrectionIsRefusedWhileAVerdictIsPending() {
        when(resultRepository.countByAssessment_AssessmentIdAndFinalStatus(
                ASSESSMENT_ID, AssessmentResult.FinalStatus.PENDING)).thenReturn(2L);
        // No live proctoring session is holding the policy lock.
        when(proctoringSessionRepository
                .findByAssessment_AssessmentIdAndStatusInOrderByStartedAtDesc(eq(ASSESSMENT_ID), anyList()))
                .thenReturn(List.of());

        CreateAssessmentRequest request = new CreateAssessmentRequest();
        request.setResultVisibility("IMMEDIATE");
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.updateAssessmentSettings(ASSESSMENT_ID, request, INSTRUCTOR_EMAIL));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason().contains("verdict"), ex.getReason());
    }

    // ── the attempt history ─────────────────────────────────────────────────

    @Test
    void theAttemptHistoryListsEveryAttemptIncludingTheVoidedOnes() {
        AssessmentAttempt graded = AssessmentAttempt.builder().attemptId(900L).assessment(assessment)
                .student(student).attemptNumber(1).attemptCycle(1)
                .status(AssessmentAttempt.AttemptStatus.COMPLETED).build();
        AssessmentAttempt voided = AssessmentAttempt.builder().attemptId(901L).assessment(assessment)
                .student(student).attemptNumber(2).attemptCycle(1)
                .status(AssessmentAttempt.AttemptStatus.TERMINATED).build();
        when(attemptRepository.findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                ASSESSMENT_ID, STUDENT_ID)).thenReturn(List.of(graded, voided));
        when(resultRepository.findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                ASSESSMENT_ID, STUDENT_ID)).thenReturn(List.of(
                        AssessmentResult.builder().resultId(70L).attempt(graded).attemptNumber(1)
                                .percentage(80.0d).totalScore(80.0d).maxScore(100.0d)
                                .finalStatus(AssessmentResult.FinalStatus.CLEARED).published(true).build()));

        var history = service.getStudentAttemptHistory(ASSESSMENT_ID, STUDENT_ID);

        assertEquals(2, history.getTotalAttempts());
        assertEquals(2, history.getAttempts().size());
        assertEquals("COMPLETED", history.getAttempts().get(0).getStatus());
        assertEquals(80.0d, history.getAttempts().get(0).getPercentage(), 0.001);
        // The terminated attempt is listed too — it is part of the history even
        // though it produced no result.
        assertEquals("TERMINATED", history.getAttempts().get(1).getStatus());
        assertNull(history.getAttempts().get(1).getPercentage());
    }
}
