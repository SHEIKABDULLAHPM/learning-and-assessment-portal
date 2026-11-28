package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.AssessmentResultResponse;
import com.miniprojects.learnandassessportal.dto.StudentResultStatusResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentSubmission;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringPolicyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * A multi-section assessment result must be reported PER SECTION, against each section's
 * own configuration, in addition to the existing flat question-wise detail.
 *
 * <p>Bug: results were only ever question-wise, so a multi-section assessment produced one
 * undifferentiated block of questions with no section marks, percentage, pass verdict or
 * completion status — an instructor or student could not see how the student did in any
 * individual section, and a section configured with its own max/pass marks had no effect on
 * anything.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentSectionResultTest {

    private static final Long ASSESSMENT_ID = 6098L;

    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private ProctoringPolicyRepository proctoringPolicyRepository;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks private AssessmentService service;

    private Assessment assessment;
    private AssessmentSection codingSection;
    private AssessmentSection mcqSection;
    private AssessmentAttempt attempt;
    private List<AssessmentQuestion> bank;

    @BeforeEach
    void setUp() {
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Multi Section")
                .passMarks(50).resultVisibility(Assessment.ResultVisibility.IMMEDIATE)
                .build();
        // Section 1 is configured INDEPENDENTLY of the assessment: its own max and pass marks.
        codingSection = AssessmentSection.builder().sectionId(1L).assessment(assessment)
                .title("Coding").displayOrder(1).maxMarks(40.0d).passMarks(20.0d).build();
        mcqSection = AssessmentSection.builder().sectionId(2L).assessment(assessment)
                .title("MCQ").displayOrder(2).build(); // inherits 100 / 50

        bank = new ArrayList<>();
        bank.add(AssessmentQuestion.builder().questionId(1L).assessment(assessment)
                .title("C1").marks(20).difficulty(AssessmentQuestion.Difficulty.EASY).section(codingSection).build());
        bank.add(AssessmentQuestion.builder().questionId(2L).assessment(assessment)
                .title("C2").marks(20).difficulty(AssessmentQuestion.Difficulty.EASY).section(codingSection).build());
        bank.add(AssessmentQuestion.builder().questionId(11L).assessment(assessment)
                .title("M1").marks(25).difficulty(AssessmentQuestion.Difficulty.EASY).section(mcqSection).build());
        bank.add(AssessmentQuestion.builder().questionId(12L).assessment(assessment)
                .title("M2").marks(25).difficulty(AssessmentQuestion.Difficulty.EASY).section(mcqSection).build());

        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID)).thenReturn(bank);
        when(questionRepository.findByQuestionIdInAndAssessment_AssessmentId(anyList(), eq(ASSESSMENT_ID))).thenReturn(bank);
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(ASSESSMENT_ID)).thenReturn(Optional.empty());

        attempt = AssessmentAttempt.builder().attemptId(900L).assessment(assessment)
                .questionSetJson("{\"sections\":[{\"sectionId\":1,\"questionIds\":[1,2]},"
                        + "{\"sectionId\":2,\"questionIds\":[11,12]}]}")
                .build();
    }

    private AssessmentResultResponse.QuestionSubmissionDetail detail(Long qid, double score, String status) {
        return AssessmentResultResponse.QuestionSubmissionDetail.builder()
                .questionId(qid).score(score).status(status).build();
    }

    @SuppressWarnings("unchecked")
    private List<AssessmentResultResponse.SectionResult> sectionResults(
            List<AssessmentResultResponse.QuestionSubmissionDetail> details) throws Exception {
        Method m = AssessmentService.class.getDeclaredMethod(
                "buildSectionResults", Assessment.class, Double.class, List.class, AssessmentAttempt.class);
        m.setAccessible(true);
        return (List<AssessmentResultResponse.SectionResult>) m.invoke(service, assessment, Double.valueOf(100.0d), details, attempt);
    }

    /**
     * A section with its OWN max marks is reported against those marks, not the
     * assessment's. Section 1 is configured 40 marks / pass 20; the student scored 100%
     * on C1 and 50% on C2, i.e. 20 + 10 = 30 of 40.
     */
    @Test
    void sectionIsReportedAgainstItsOwnMaxAndPassMarks() throws Exception {
        List<AssessmentResultResponse.SectionResult> sections = sectionResults(
                List.of(detail(1L, 100d, "PASSED"), detail(2L, 50d, "PASSED"),
                        detail(11L, 60d, "PASSED"), detail(12L, 60d, "PASSED")));

        assertEquals(2, sections.size());

        AssessmentResultResponse.SectionResult coding = sections.get(0);
        assertEquals(1L, coding.getSectionId());
        assertEquals("Coding", coding.getSectionTitle());
        assertEquals(40.0d, coding.getMaxMarks(), 0.001d, "the section's own max marks must be used");
        assertEquals(30.0d, coding.getObtainedMarks(), 0.001d);
        assertEquals(75.0d, coding.getPercentage(), 0.001d);
        assertEquals(20.0d, coding.getPassMarks(), 0.001d, "the section's own pass mark must be used");
        assertTrue(coding.getPassed(), "30/40 = 75% clears the section's own pass mark of 20");
        assertEquals(2, coding.getTotalQuestions());
        assertEquals(2, coding.getAnsweredQuestions());
        assertEquals("COMPLETED", coding.getStatus());
    }

    /**
     * A section that does NOT override its max marks is graded against the sum of ITS OWN
     * drawn questions, inheriting only the assessment's pass mark.
     *
     * <p>Bug: it fell back to the whole assessment's max marks, so every section of a
     * multi-section paper was reported against the full paper's total. A section could then
     * never reach 100% — a perfectly answered section showed e.g. 25% — and a section
     * configured with its own pass mark could never be cleared.</p>
     */
    @Test
    void sectionWithoutOverrideIsGradedAgainstItsOwnDrawnQuestions() throws Exception {
        List<AssessmentResultResponse.SectionResult> sections = sectionResults(
                List.of(detail(1L, 100d, "PASSED"), detail(2L, 50d, "PASSED"),
                        detail(11L, 60d, "PASSED"), detail(12L, 60d, "PASSED")));

        AssessmentResultResponse.SectionResult mcq = sections.get(1);
        assertEquals(2L, mcq.getSectionId());
        assertEquals(50.0d, mcq.getMaxMarks(), 0.001d,
                "the section must be graded against its own 2 x 25 = 50 drawn marks, not the assessment's 100");
        assertEquals(50.0d, mcq.getPassMarks(), 0.001d, "the pass mark is the one setting still inherited");
        assertEquals(30.0d, mcq.getObtainedMarks(), 0.001d, "60% of 25 twice = 15 + 15");
        assertEquals(60.0d, mcq.getPercentage(), 0.001d);
        assertTrue(mcq.getPassed(), "30/50 = 60% clears the inherited pass mark of 50");
    }

    /**
     * The stored per-question score is percentage-like (100.0 = correct, or passed/total
     * * 100 for coding) and must be converted into that question's raw marks.
     *
     * <p>Bug: the score was summed as if it were already raw marks, so a fully correct
     * 25-mark MCQ contributed 100 marks to its section — more than the section was even
     * worth — and every section percentage was meaningless.</p>
     */
    @Test
    void percentageLikeScoresAreConvertedIntoRawMarks() throws Exception {
        List<AssessmentResultResponse.SectionResult> sections = sectionResults(
                List.of(detail(1L, 100d, "PASSED"), detail(2L, 100d, "PASSED"),
                        detail(11L, 100d, "PASSED"), detail(12L, 100d, "PASSED")));

        AssessmentResultResponse.SectionResult mcq = sections.get(1);
        assertEquals(50.0d, mcq.getObtainedMarks(), 0.001d,
                "two fully correct 25-mark questions are 50 marks, not 200");
        assertEquals(100.0d, mcq.getPercentage(), 0.001d, "a fully correct section must read 100%");
        assertTrue(mcq.getPassed());

        AssessmentResultResponse.SectionResult coding = sections.get(0);
        assertEquals(40.0d, coding.getObtainedMarks(), 0.001d,
                "two fully correct 20-mark questions are 40 marks, not 200");
    }

    /** A section that only partly answered reports IN_PROGRESS, not COMPLETED. */
    @Test
    void partlyAnsweredSectionIsInProgress() throws Exception {
        List<AssessmentResultResponse.SectionResult> sections = sectionResults(
                List.of(detail(1L, 100d, "PASSED"), detail(11L, 100d, "PASSED")));

        AssessmentResultResponse.SectionResult coding = sections.get(0);
        assertEquals("IN_PROGRESS", coding.getStatus());
        assertEquals(1, coding.getAnsweredQuestions());
        assertEquals(2, coding.getTotalQuestions());
    }

    /** An untouched section is reported as NOT_STARTED with zero marks, not omitted. */
    @Test
    void untouchedSectionIsReportedAsNotStarted() throws Exception {
        List<AssessmentResultResponse.SectionResult> sections = sectionResults(
                List.of(detail(1L, 100d, "PASSED"), detail(2L, 0d, "PASSED")));

        AssessmentResultResponse.SectionResult mcq = sections.stream()
                .filter(s -> Long.valueOf(2L).equals(s.getSectionId())).findFirst().orElseThrow();
        assertEquals("NOT_STARTED", mcq.getStatus());
        assertEquals(0, mcq.getAnsweredQuestions());
        assertEquals(0.0d, mcq.getObtainedMarks(), 0.001d);
        assertEquals(2, mcq.getQuestions().size(), "its questions are still listed, just unanswered");
    }

    /** Each section carries only its own questions. */
    @Test
    void eachSectionCarriesOnlyItsOwnQuestions() throws Exception {
        List<AssessmentResultResponse.SectionResult> sections = sectionResults(
                List.of(detail(1L, 100d, "PASSED"), detail(2L, 50d, "PASSED"),
                        detail(11L, 60d, "PASSED"), detail(12L, 60d, "PASSED")));

        assertEquals(2, sections.get(0).getQuestions().size());
        assertEquals(2, sections.get(1).getQuestions().size());
        assertTrue(sections.get(0).getQuestions().stream()
                .allMatch(q -> q.getQuestionId() == 1L || q.getQuestionId() == 2L));
        assertTrue(sections.get(1).getQuestions().stream()
                .allMatch(q -> q.getQuestionId() == 11L || q.getQuestionId() == 12L));
    }

    /** An assessment with no sections produces no section results — every old result is unchanged. */
    @Test
    void assessmentWithoutSectionsProducesNoSectionResults() throws Exception {
        for (AssessmentQuestion question : bank) {
            question.setSection(null);
        }
        List<AssessmentResultResponse.SectionResult> sections = sectionResults(
                List.of(detail(1L, 100d, "PASSED")));

        assertTrue(sections.isEmpty(), "no sections means no section results");
    }

    /** A legacy result with no attempt cannot be grouped, so it degrades to no sections. */
    @Test
    void resultWithoutAttemptProducesNoSectionResults() throws Exception {
        Method m = AssessmentService.class.getDeclaredMethod(
                "buildSectionResults", Assessment.class, Double.class, List.class, AssessmentAttempt.class);
        m.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<AssessmentResultResponse.SectionResult> sections = (List<AssessmentResultResponse.SectionResult>)
                m.invoke(service, assessment, Double.valueOf(100.0d), List.of(detail(1L, 100d, "PASSED")), null);

        assertTrue(sections.isEmpty());
    }

    private AssessmentSubmission submission(Long qid, double score) {
        AssessmentQuestion question = null;
        for (AssessmentQuestion candidate : bank) {
            if (candidate.getQuestionId().equals(qid)) {
                question = candidate;
                break;
            }
        }
        return AssessmentSubmission.builder()
                .question(question)
                .attempt(attempt)
                .score(score)
                .status(AssessmentSubmission.SubmissionStatus.PASSED)
                .build();
    }

    private void stubResult(AssessmentResult result) {
        when(resultRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(ASSESSMENT_ID, 5))
                .thenReturn(Optional.of(result));
        when(submissionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(ASSESSMENT_ID, 5))
                .thenReturn(List.of(submission(1L, 100d), submission(2L, 50d),
                        submission(11L, 60d), submission(12L, 60d)));
    }

    /**
     * The student's completion page reads {@code GET /assessments/{id}/result-status}, not
     * the heavyweight result endpoint, so the per-section breakdown only reaches the student
     * if that DTO carries it too.
     *
     * <p>Bug: the page rendered a section breakdown fed from this response, but the DTO had
     * no such field, so it was silently absent and the student never saw their section
     * marks — while the instructor, reading {@code getStudentReport}, did.</p>
     */
    @Test
    void studentResultStatusExposesTheSameSectionResultsAsTheReport() {
        stubResult(AssessmentResult.builder()
                .resultId(1L).assessment(assessment).attempt(attempt)
                .maxScore(100.0d).percentage(60.0d)
                .finalStatus(AssessmentResult.FinalStatus.CLEARED)
                .build());

        StudentResultStatusResponse status = service.getStudentResultStatus(ASSESSMENT_ID, 5);

        assertNotNull(status.getSectionResults(), "the student's status payload must carry section results");
        assertEquals(2, status.getSectionResults().size());

        AssessmentResultResponse.SectionResult coding = status.getSectionResults().get(0);
        assertEquals(1L, coding.getSectionId());
        assertEquals("Coding", coding.getSectionTitle());
        assertEquals(40.0d, coding.getMaxMarks(), 0.001d);
        assertEquals(30.0d, coding.getObtainedMarks(), 0.001d);
        assertTrue(coding.getPassed());

        AssessmentResultResponse.SectionResult mcq = status.getSectionResults().get(1);
        assertEquals(2L, mcq.getSectionId());
        assertEquals(50.0d, mcq.getMaxMarks(), 0.001d);
        assertEquals(30.0d, mcq.getObtainedMarks(), 0.001d);
    }

    /** A legacy result with no attempt must degrade to no sections, not fail the whole call. */
    @Test
    void studentResultStatusWithoutAttemptHasNoSectionResults() {
        when(resultRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(ASSESSMENT_ID, 5))
                .thenReturn(Optional.of(AssessmentResult.builder()
                        .resultId(2L).assessment(assessment)
                        .maxScore(100.0d).percentage(60.0d)
                        .finalStatus(AssessmentResult.FinalStatus.CLEARED)
                        .build()));

        StudentResultStatusResponse status = service.getStudentResultStatus(ASSESSMENT_ID, 5);

        assertTrue(status.isHasResult());
        assertNotNull(status.getSectionResults());
        assertTrue(status.getSectionResults().isEmpty());
    }

    /** A student who has never finished still gets a clean payload. */
    @Test
    void studentWithoutResultGetsNoSectionResults() {
        when(resultRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(ASSESSMENT_ID, 5))
                .thenReturn(Optional.empty());

        StudentResultStatusResponse status = service.getStudentResultStatus(ASSESSMENT_ID, 5);

        assertFalse(status.isHasResult());
        assertTrue(status.getSectionResults() == null || status.getSectionResults().isEmpty());
    }

    /**
     * STU-002 (audit §G#1): a MANUAL-visibility result the instructor has not published
     * must not expose a single grade on the student's always-200 status payload.
     *
     * <p>Bug: {@code getStudentResultStatus} returned the raw percentage, pass verdict,
     * section marks and per-question scores while {@code getResult} correctly 403'd — so
     * the "Result Awaited" page could read the real grade straight off the status call.</p>
     */
    @Test
    void unpublishedManualResultWithholdsEveryGradeUntilPublished() {
        assessment.setResultVisibility(Assessment.ResultVisibility.MANUAL);
        stubResult(AssessmentResult.builder()
                .resultId(7L).assessment(assessment).attempt(attempt)
                .maxScore(100.0d).percentage(60.0d)
                .finalStatus(AssessmentResult.FinalStatus.CLEARED)
                .verdictReason("manual correction pending")
                .instructorFeedback("review the edge cases")
                .published(false)
                .build());

        StudentResultStatusResponse status = service.getStudentResultStatus(ASSESSMENT_ID, 5);

        assertTrue(status.isHasResult(), "the contract stays 200 + hasResult for the awaited state");
        assertEquals("MANUAL", status.getResultVisibility());
        assertEquals("CLEARED", status.getFinalStatus(), "status colour is shown; grades are not");
        assertFalse(status.isPublished());
        assertNull(status.getPercentage(), "an unpublished percentage must be withheld");
        assertFalse(status.isPassed(), "an unpublished result must never read as passed");
        assertTrue(status.getSectionResults() == null || status.getSectionResults().isEmpty(),
                "section marks must be withheld until the verdict is published");
        assertTrue(status.getAttendedQuestions() == null || status.getAttendedQuestions().isEmpty(),
                "per-question scores and source code must be withheld too");
        assertNull(status.getVerdictReason());
        assertNull(status.getInstructorFeedback());
        assertFalse(status.isCodeReviewEligible());
        assertFalse(status.isCodeReviewCriteriaMet());
        assertNull(status.getCodeReviewCriteriaFeedback());
    }

    /** Once the instructor publishes, the same payload exposes exactly what IMMEDIATE shows. */
    @Test
    void publishedManualResultExposesTheGradesItWithheldWhilePending() {
        assessment.setResultVisibility(Assessment.ResultVisibility.MANUAL);
        stubResult(AssessmentResult.builder()
                .resultId(8L).assessment(assessment).attempt(attempt)
                .maxScore(100.0d).percentage(60.0d)
                .finalStatus(AssessmentResult.FinalStatus.CLEARED)
                .verdictReason("manual correction passed")
                .published(true)
                .build());

        StudentResultStatusResponse status = service.getStudentResultStatus(ASSESSMENT_ID, 5);

        assertTrue(status.isHasResult());
        assertTrue(status.isPublished());
        assertEquals(60.0d, status.getPercentage(), 0.001d);
        assertTrue(status.isPassed(), "60 >= the assessment pass mark of 50");
        assertEquals("manual correction passed", status.getVerdictReason());
        assertNotNull(status.getSectionResults());
        assertEquals(2, status.getSectionResults().size(), "section marks return with publication");
    }

    /**
     * When student passes one section (e.g. Coding 75% >= 20%) but fails another (e.g. MCQ 20% < 50%),
     * the overall assessment result must be Fail even if total score is above overall pass marks.
     */
    @Test
    void whenOneSectionPassesAndAnotherFails_overallAssessmentFails() {
        assessment.setPassMarks(30); // lenient overall pass mark: 40/90 = 44.4% >= 30%
        AssessmentResult result = AssessmentResult.builder()
                .resultId(10L).assessment(assessment).attempt(attempt)
                .totalScore(40.0d).maxScore(90.0d).percentage(44.44d)
                .finalStatus(AssessmentResult.FinalStatus.NOT_CLEARED)
                .published(true)
                .build();
        stubResult(result);
        when(submissionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(ASSESSMENT_ID, 5))
                .thenReturn(List.of(
                        submission(1L, 100d), // C1 100%
                        submission(2L, 50d),  // C2 50% -> 30/40 = 75% (pass 20)
                        submission(11L, 20d), // M1 20%
                        submission(12L, 20d)  // M2 20% -> 10/50 = 20% (fail 50)
                ));

        StudentResultStatusResponse status = service.getStudentResultStatus(ASSESSMENT_ID, 5);

        assertNotNull(status.getSectionResults());
        assertEquals(2, status.getSectionResults().size());
        assertTrue(status.getSectionResults().get(0).getPassed(), "Coding section passed");
        assertFalse(status.getSectionResults().get(1).getPassed(), "MCQ section failed");
        assertFalse(status.isPassed(), "Overall paper must be FAILED because MCQ section failed");
        assertEquals("FAILED", status.getDerivedStatus());
    }

    /**
     * When student passes all mandatory sections, overall assessment passes.
     */
    @Test
    void whenAllMandatorySectionsPass_overallAssessmentPasses() {
        assessment.setPassMarks(50);
        AssessmentResult result = AssessmentResult.builder()
                .resultId(11L).assessment(assessment).attempt(attempt)
                .totalScore(60.0d).maxScore(90.0d).percentage(66.67d)
                .finalStatus(AssessmentResult.FinalStatus.CLEARED)
                .published(true)
                .build();
        stubResult(result);
        when(submissionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(ASSESSMENT_ID, 5))
                .thenReturn(List.of(
                        submission(1L, 100d), // C1 100%
                        submission(2L, 50d),  // C2 50% -> 30/40 = 75% (pass 20)
                        submission(11L, 60d), // M1 60%
                        submission(12L, 60d)  // M2 60% -> 30/50 = 60% (pass 50)
                ));

        StudentResultStatusResponse status = service.getStudentResultStatus(ASSESSMENT_ID, 5);

        assertNotNull(status.getSectionResults());
        assertEquals(2, status.getSectionResults().size());
        assertTrue(status.getSectionResults().get(0).getPassed(), "Coding section passed");
        assertTrue(status.getSectionResults().get(1).getPassed(), "MCQ section passed");
        assertTrue(status.isPassed(), "Overall paper passed");
        assertEquals("PASSED", status.getDerivedStatus());
    }
}
