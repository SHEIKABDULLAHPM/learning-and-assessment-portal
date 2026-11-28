package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AssessmentResultResponse;
import com.miniprojects.learnandassessportal.dto.SectionProgressResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.AssessmentSection;
import com.miniprojects.learnandassessportal.model.AssessmentSubmission;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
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
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

/**
 * The live in-exam section progress must be the SAME numbers the final result persists, and
 * must degrade honestly when a student has not started yet.
 *
 * <p>Without this, the panel a student watches for an hour could disagree with the result
 * they are graded on — the exact class of defect that only shows up after a real exam.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentSectionProgressEndpointTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final Integer COURSE_ID = 1;
    private static final Integer USER_ID = 5210;

    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private ProctoringPolicyRepository proctoringPolicyRepository;
    @Mock private CourseEnrollmentRepository enrollmentRepository;

    @Spy @InjectMocks private AssessmentService service;

    private Assessment assessment;
    private AssessmentSection codingSection;
    private AssessmentAttempt attempt;
    private List<AssessmentQuestion> bank;

    @BeforeEach
    void setUp() {
        Course course = new Course();
        course.setCourseId(COURSE_ID);
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Mixed Paper").course(course)
                .passMarks(50).negativeMarking(0.0d)
                .resultVisibility(Assessment.ResultVisibility.IMMEDIATE)
                .build();
        codingSection = AssessmentSection.builder().sectionId(1L).assessment(assessment)
                .title("Coding").displayOrder(1).maxMarks(40.0d).build();

        bank = new ArrayList<>();
        bank.add(AssessmentQuestion.builder().questionId(1L).assessment(assessment)
                .title("C1").marks(20).section(codingSection)
                .difficulty(AssessmentQuestion.Difficulty.EASY).build());
        bank.add(AssessmentQuestion.builder().questionId(2L).assessment(assessment)
                .title("C2").marks(20).section(codingSection)
                .difficulty(AssessmentQuestion.Difficulty.EASY).build());

        when(questionRepository.findByAssessment_AssessmentIdOrderByDifficultyAsc(ASSESSMENT_ID)).thenReturn(bank);
        when(questionRepository.findByQuestionIdInAndAssessment_AssessmentId(anyList(), eq(ASSESSMENT_ID))).thenReturn(bank);
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(ASSESSMENT_ID)).thenReturn(Optional.empty());
        when(enrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(COURSE_ID, USER_ID)).thenReturn(true);

        User student = new User();
        student.setUserId(USER_ID);
        attempt = AssessmentAttempt.builder().attemptId(900L).assessment(assessment).student(student)
                // A live attempt inside its window: the panel is only allowed to publish
                // marks while the exam is still running (or inside the finish grace).
                .status(AssessmentAttempt.AttemptStatus.IN_PROGRESS)
                .deadlineAt(LocalDateTime.now().plusHours(1))
                .questionSetJson("{\"sections\":[{\"sectionId\":1,\"questionIds\":[1,2]},"
                        + "{\"sectionId\":2,\"questionIds\":[]}]}")
                .build();

        doReturn(assessment).when(service).getAssessmentById(ASSESSMENT_ID);
        doReturn(attempt).when(service).resolveCurrentAttempt(ASSESSMENT_ID, USER_ID);
    }

    private AssessmentSubmission submission(Long qid, Double score, AssessmentSubmission.SubmissionStatus status) {
        return AssessmentSubmission.builder().question(bank.stream()
                        .filter(q -> Long.valueOf(qid).equals(q.getQuestionId())).findFirst().orElseThrow())
                .score(score).status(status).build();
    }

    /**
     * The live overall MUST equal the sum of the live section cards — the panel cannot show
     * one number per section and a different total.
     */
    @Test
    void overallIsTheSumOfTheSectionCards() {
        when(submissionRepository.findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(eq(ASSESSMENT_ID), eq(USER_ID)))
                .thenReturn(List.of(submission(1L, 100.0d, AssessmentSubmission.SubmissionStatus.PASSED)));
        when(submissionRepository.findByAssessment_AssessmentIdAndStudent_UserIdAndAttempt_AttemptIdOrderBySubmittedAtDesc(
                eq(ASSESSMENT_ID), eq(USER_ID), eq(900L)))
                .thenReturn(List.of(submission(1L, 100.0d, AssessmentSubmission.SubmissionStatus.PASSED)));

        SectionProgressResponse progress = service.getSectionProgress(ASSESSMENT_ID, USER_ID);

        assertNotNull(progress);
        assertEquals(1, progress.getSections().size(), "only the drawn section has a card");
        AssessmentResultResponse.SectionResult coding = progress.getSections().get(0);
        assertEquals(1L, coding.getSectionId());
        assertEquals("Coding", coding.getSectionTitle());
        assertEquals(40.0d, coding.getMaxMarks(), 0.001d, "the configured section maximum is used");
        assertEquals(20.0d, coding.getObtainedMarks(), 0.001d, "one fully correct 20-mark question");

        SectionProgressResponse.Overall overall = progress.getOverall();
        assertEquals(coding.getObtainedMarks(), overall.getObtainedMarks(), 0.0001d);
        assertEquals(coding.getMaxMarks(), overall.getMaxMarks(), 0.0001d);
        assertEquals(2, overall.getTotalQuestions(), "both drawn coding questions are counted");
        assertEquals(1, overall.getCorrectQuestions());
        assertEquals(1, overall.getUnansweredQuestions(), "C2 was never touched but is in the denominator");
        assertEquals(1, overall.getAnsweredQuestions());
        assertNull(overall.getPassed(), "the live panel never renders a pass/fail verdict");
        assertEquals(50.0d, overall.getPercentage(), 0.001d, "20 of 40 is 50%");
        assertEquals(50, overall.getPassMarks(), "the assessment pass percentage is reported, not rewritten");
    }

    /** A student who has not started yet sees a well-formed empty panel, not a 500. */
    @Test
    void aStudentWhoHasNotStartedSeesNoSectionsAndNoMarks() {
        doReturn(null).when(service).resolveCurrentAttempt(ASSESSMENT_ID, USER_ID);

        SectionProgressResponse progress = service.getSectionProgress(ASSESSMENT_ID, USER_ID);

        assertNotNull(progress);
        assertTrue(progress.getSections().isEmpty(), "nothing drawn yet means nothing to show");
        assertNotNull(progress.getOverall());
        assertEquals(0.0d, progress.getOverall().getObtainedMarks(), 0.001d);
        assertEquals(0.0d, progress.getOverall().getMaxMarks(), 0.001d);
        assertNull(progress.getOverall().getPercentage(), "0 of 0 is not 0% — it is not yet scorable");
        assertNull(progress.getOverall().getPassed(), "a live panel must not render a pass/fail verdict");
        assertTrue(Boolean.TRUE.equals(progress.getLive()), "it is still live, not a final verdict");
    }

    /**
     * The panel is for the enrolled student only. A student from another course must not be
     * able to read a paper's live marks.
     */
    @Test
    void aStudentNotEnrolledInTheCourseIsRefused() {
        when(enrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(COURSE_ID, USER_ID)).thenReturn(false);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.getSectionProgress(ASSESSMENT_ID, USER_ID));
        assertEquals(403, ex.getStatusCode().value());
    }

    /**
     * Reading the live panel must never persist anything — in particular it must not freeze
     * the question set as a side effect, which would silently change what a later attempt
     * is allowed to draw.
     */
    @Test
    void readingThePanelDoesNotFreezeOrWriteAnything() {
        when(submissionRepository.findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(eq(ASSESSMENT_ID), eq(USER_ID)))
                .thenReturn(List.of(submission(1L, 100.0d, AssessmentSubmission.SubmissionStatus.PASSED)));
        when(submissionRepository.findByAssessment_AssessmentIdAndStudent_UserIdAndAttempt_AttemptIdOrderBySubmittedAtDesc(
                eq(ASSESSMENT_ID), eq(USER_ID), eq(900L)))
                .thenReturn(List.of(submission(1L, 100.0d, AssessmentSubmission.SubmissionStatus.PASSED)));

        service.getSectionProgress(ASSESSMENT_ID, USER_ID);

        org.mockito.Mockito.verify(submissionRepository, org.mockito.Mockito.never())
                .save(org.mockito.ArgumentMatchers.any(AssessmentSubmission.class));
        org.mockito.Mockito.verify(resultRepository, org.mockito.Mockito.never())
                .save(org.mockito.ArgumentMatchers.any(AssessmentResult.class));
        org.mockito.Mockito.verify(attemptRepository, org.mockito.Mockito.never())
                .save(org.mockito.ArgumentMatchers.any(AssessmentAttempt.class));
    }

    /**
     * Once the attempt is graded, the live panel must publish no figures at all — the
     * graded numbers belong to the result page, which enforces the assessment's own
     * publish/visibility gate. Handing them out here would bypass that gate.
     */
    @Test
    void aGradedAttemptPublishesNoMarks() {
        doReturn(AssessmentAttempt.builder().attemptId(900L).assessment(assessment)
                .status(AssessmentAttempt.AttemptStatus.COMPLETED)
                .deadlineAt(LocalDateTime.now().plusHours(1))
                .questionSetJson("{\"sections\":[{\"sectionId\":1,\"questionIds\":[1,2]}]}")
                .build()).when(service).resolveCurrentAttempt(ASSESSMENT_ID, USER_ID);
        when(submissionRepository.findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(
                eq(ASSESSMENT_ID), eq(USER_ID)))
                .thenReturn(List.of(submission(1L, 100.0d, AssessmentSubmission.SubmissionStatus.PASSED)));

        SectionProgressResponse progress = service.getSectionProgress(ASSESSMENT_ID, USER_ID);

        assertEquals(900L, progress.getAttemptId(), "the attempt is still identified");
        assertTrue(progress.getSections().isEmpty(), "a graded paper shows no live section cards");
        assertEquals(0.0d, progress.getOverall().getObtainedMarks(), 0.001d);
        assertEquals(0.0d, progress.getOverall().getMaxMarks(), 0.001d);
        assertNull(progress.getOverall().getPercentage(), "no marks means no percentage to quote");
        assertNull(progress.getOverall().getPassed());
    }

    /**
     * A submitted attempt whose window closed beyond the finish grace is also outside the
     * live window, so a later poll cannot keep reading running totals for an exam that has
     * already ended.
     */
    @Test
    void aSubmittedAttemptPastTheFinishGracePublishesNoMarks() {
        doReturn(AssessmentAttempt.builder().attemptId(900L).assessment(assessment)
                .status(AssessmentAttempt.AttemptStatus.SUBMITTED)
                .deadlineAt(LocalDateTime.now().minusMinutes(30))
                .questionSetJson("{\"sections\":[{\"sectionId\":1,\"questionIds\":[1,2]}]}")
                .build()).when(service).resolveCurrentAttempt(ASSESSMENT_ID, USER_ID);
        when(submissionRepository.findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(
                eq(ASSESSMENT_ID), eq(USER_ID)))
                .thenReturn(List.of(submission(1L, 100.0d, AssessmentSubmission.SubmissionStatus.PASSED)));

        SectionProgressResponse progress = service.getSectionProgress(ASSESSMENT_ID, USER_ID);

        assertTrue(Boolean.TRUE.equals(progress.getSubmitted()), "the payload still reports it was submitted");
        assertTrue(progress.getSections().isEmpty(), "the live window is closed");
        assertEquals(0.0d, progress.getOverall().getMaxMarks(), 0.001d);
        assertNull(progress.getOverall().getPercentage());
    }
}
