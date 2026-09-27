package com.miniprojects.learnandassessportal.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniprojects.learnandassessportal.dto.AssessmentReportResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentTestCaseRepository;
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
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * The instructor/admin per-student report must carry the SECTION identity of every
 * question (Assessment -&gt; Section -&gt; Question) so a multi-section assessment can be
 * opened and reviewed section by section.
 *
 * <p>Bug: {@code AssessmentReportResponse.ReportQuestionDetail} had no section fields, so
 * the report returned one flattened question list. A reader could not tell which questions
 * belonged to the Coding section versus the MCQ section — the section structure that the
 * student's own result page shows (sectionResults) was lost on the report side, which is
 * exactly the "Question-wise Analysis replaces the section structure" failure mode.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentSectionReportDetailTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Integer STUDENT_ID = 7211;
    private static final String INSTRUCTOR = "owner@example.com";

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentTestCaseRepository testCaseRepository;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProctoringPolicyRepository proctoringPolicyRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private ObjectProvider<ProctoringService> proctoringServiceProvider;
    @Mock private ProctoringService proctoringService;
    @Spy private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks private AssessmentService service;

    private Assessment assessment;
    private AssessmentSection codingSection;
    private AssessmentSection mcqSection;

    @BeforeEach
    void setUp() {
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Full Stack")
                .passMarks(50).build();

        codingSection = AssessmentSection.builder().sectionId(1L).assessment(assessment)
                .title("Coding").displayOrder(1).build();
        mcqSection = AssessmentSection.builder().sectionId(2L).assessment(assessment)
                .title("MCQ").displayOrder(2).build();

        List<AssessmentQuestion> bank = new ArrayList<>();
        bank.add(AssessmentQuestion.builder().questionId(1L).assessment(assessment)
                .title("Two Sum").marks(40).difficulty(AssessmentQuestion.Difficulty.EASY)
                .section(codingSection).build());
        bank.add(AssessmentQuestion.builder().questionId(11L).assessment(assessment)
                .title("Working directory").marks(25).difficulty(AssessmentQuestion.Difficulty.EASY)
                .section(mcqSection)
                .optionsJson("[\"pwd\",\"ls\",\"cd\"]").correctAnswer("pwd").build());
        // Legacy question with no section FK: must be reported as unsectioned, never
        // dropped and never filed under an unrelated section.
        bank.add(AssessmentQuestion.builder().questionId(99L).assessment(assessment)
                .title("Legacy").marks(10).difficulty(AssessmentQuestion.Difficulty.EASY).build());

        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID))
                .thenReturn(bank);
        when(testCaseRepository.findByQuestion_QuestionIdOrderByTestCaseOrderAsc(any()))
                .thenReturn(List.of());
        when(submissionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(
                        ASSESSMENT_ID, STUDENT_ID)).thenReturn(List.of());
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(ASSESSMENT_ID))
                .thenReturn(Optional.empty());
        when(attemptRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                        ASSESSMENT_ID, STUDENT_ID)).thenReturn(Optional.empty());
        when(userRepository.findById(STUDENT_ID))
                .thenReturn(Optional.of(User.builder().userId(STUDENT_ID).build()));
        when(proctoringServiceProvider.getObject()).thenReturn(proctoringService);
    }

    private AssessmentReportResponse.ReportQuestionDetail detail(
            AssessmentReportResponse report, Long questionId) {
        return report.getQuestions().stream()
                .filter(d -> questionId.equals(d.getQuestionId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "question " + questionId + " missing from report"));
    }

    @Test
    void everyReportQuestionCarriesItsOwnSectionIdentity() {
        AssessmentReportResponse report =
                service.getStudentReport(ASSESSMENT_ID, STUDENT_ID, INSTRUCTOR);

        assertEquals(3, report.getQuestions().size());

        AssessmentReportResponse.ReportQuestionDetail coding = detail(report, 1L);
        assertEquals(1L, coding.getSectionId());
        assertEquals("Coding", coding.getSectionTitle());
        assertEquals(1, coding.getSectionDisplayOrder());
        assertEquals(40, coding.getMarks());
        assertNull(coding.getCorrectAnswer());

        AssessmentReportResponse.ReportQuestionDetail mcq = detail(report, 11L);
        assertEquals(2L, mcq.getSectionId());
        assertEquals("MCQ", mcq.getSectionTitle());
        assertEquals(2, mcq.getSectionDisplayOrder());
        assertEquals(25, mcq.getMarks());
        // The correct answer lets the instructor verify the selected response per section.
        assertEquals("pwd", mcq.getCorrectAnswer());
    }

    @Test
    void legacyQuestionWithoutSectionIsReportedUnsectionedNotMisfiled() {
        AssessmentReportResponse report =
                service.getStudentReport(ASSESSMENT_ID, STUDENT_ID, INSTRUCTOR);

        AssessmentReportResponse.ReportQuestionDetail legacy = detail(report, 99L);
        assertNull(legacy.getSectionId());
        assertNull(legacy.getSectionTitle());
        assertNotNull(legacy.getMarks());
    }

    @Test
    void questionsFromDifferentSectionsAreNeverGivenTheSameSection() {
        AssessmentReportResponse report =
                service.getStudentReport(ASSESSMENT_ID, STUDENT_ID, INSTRUCTOR);

        Long codingSection = detail(report, 1L).getSectionId();
        Long mcqSection = detail(report, 11L).getSectionId();
        assertEquals(1L, codingSection);
        assertEquals(2L, mcqSection);
        // Same question asked twice gives the same section — the report is stable and
        // a section's answers can be filtered without bleeding into another section.
        assertEquals(codingSection, detail(report, 1L).getSectionId());
        assertEquals(mcqSection, detail(report, 11L).getSectionId());
    }
}
