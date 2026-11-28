package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AssessmentCodeSubmitRequest;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit test for Asynchronous Code Execution Pipeline.
 * Tests:
 * 1. submitCodeAsync creates RUNNING submission, QUEUED execution job, and returns HTTP 202 payload with statusUrl.
 * 2. getSubmissionStatus retrieves current evaluation status and metrics.
 * 3. Security gate: student cannot view another student's submission status.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AsyncCodeSubmissionTest {

    private static final Long ASSESSMENT_ID = 101L;
    private static final Long QUESTION_ID = 505L;
    private static final Integer STUDENT_ID = 10;
    private static final Integer OTHER_STUDENT_ID = 20;

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private UserRepository userRepository;
    @Mock private CourseEnrollmentRepository courseEnrollmentRepository;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private ExecutionJobRepository executionJobRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentTestCaseRepository testCaseRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private AssessmentSectionRepository assessmentSectionRepository;
    @Mock private AssessmentSectionProgressService sectionProgressService;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AssessmentAttendanceService assessmentAttendanceService;
    @Mock private ProctoringPolicyRepository proctoringPolicyRepository;

    @InjectMocks private AssessmentService assessmentService;

    private Assessment assessment;
    private AssessmentQuestion question;
    private User student;
    private AssessmentAttempt attempt;

    @BeforeEach
    void setUp() {
        Course course = new Course();
        course.setCourseId(1);

        assessment = Assessment.builder()
                .assessmentId(ASSESSMENT_ID)
                .course(course)
                .allowedCompilers("java")
                .build();

        AssessmentSection section = AssessmentSection.builder()
                .sectionId(1L)
                .assessment(assessment)
                .build();

        question = AssessmentQuestion.builder()
                .questionId(QUESTION_ID)
                .assessment(assessment)
                .section(section)
                .build();

        student = User.builder()
                .userId(STUDENT_ID)
                .email("student@example.com")
                .role(User.Role.STUDENT)
                .build();

        attempt = AssessmentAttempt.builder()
                .attemptId(999L)
                .assessment(assessment)
                .student(student)
                .status(AssessmentAttempt.AttemptStatus.IN_PROGRESS)
                .build();

        when(assessmentRepository.findById(ASSESSMENT_ID)).thenReturn(Optional.of(assessment));
        when(questionRepository.findById(QUESTION_ID)).thenReturn(Optional.of(question));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(any(), eq(STUDENT_ID)))
                .thenReturn(true);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                ASSESSMENT_ID, STUDENT_ID)).thenReturn(Optional.of(attempt));
        when(testCaseRepository.findByQuestion_QuestionIdOrderByTestCaseOrderAsc(QUESTION_ID))
                .thenReturn(List.of());

        when(submissionRepository.save(any(AssessmentSubmission.class))).thenAnswer(inv -> {
            AssessmentSubmission sub = inv.getArgument(0);
            if (sub.getSubmissionId() == null) {
                sub.setSubmissionId(888L);
            }
            return sub;
        });

        BookingSlot slot = BookingSlot.builder()
                .slotId(1L)
                .startDateTime(LocalDateTime.now().minusHours(1))
                .endDateTime(LocalDateTime.now().plusHours(1))
                .build();

        StudentBooking booking = StudentBooking.builder()
                .bookingId(1L)
                .student(student)
                .slot(slot)
                .status(StudentBooking.BookingStatus.CONFIRMED)
                .build();

        when(studentBookingRepository.findActiveBooking(STUDENT_ID, ASSESSMENT_ID))
                .thenReturn(List.of(booking));

        when(executionJobRepository.save(any(ExecutionJob.class))).thenAnswer(inv -> {
            ExecutionJob job = inv.getArgument(0);
            if (job.getJobId() == null) {
                job.setJobId(777L);
            }
            return job;
        });
    }

    @Test
    void submitCodeAsyncReturnsQueuedStatusAndStatusUrl() {
        AssessmentCodeSubmitRequest req = new AssessmentCodeSubmitRequest();
        req.setAssessmentId(ASSESSMENT_ID);
        req.setQuestionId(QUESTION_ID);
        req.setUserId(STUDENT_ID);
        req.setLanguage("java");
        req.setSourceCode("public class Solution { public static void main(String[] args){} }");

        Map<String, Object> result = assessmentService.submitCodeAsync(req);

        assertNotNull(result);
        assertEquals(888L, result.get("submissionId"));
        assertEquals(777L, result.get("jobId"));
        assertEquals("QUEUED", result.get("status"));
        assertEquals("/api/assessments/101/submissions/888/status", result.get("statusUrl"));

        verify(submissionRepository, atLeastOnce()).save(any(AssessmentSubmission.class));
        verify(executionJobRepository, atLeastOnce()).save(any(ExecutionJob.class));
    }

    @Test
    void getSubmissionStatusReturnsMetricsForOwningStudent() {
        AssessmentSubmission sub = AssessmentSubmission.builder()
                .submissionId(888L)
                .assessment(assessment)
                .student(student)
                .status(AssessmentSubmission.SubmissionStatus.PASSED)
                .score(100.0)
                .totalTestCases(5)
                .totalPassed(5)
                .visibleTestsPassed(3)
                .hiddenTestsPassed(2)
                .output("All test cases passed")
                .build();

        when(submissionRepository.findById(888L)).thenReturn(Optional.of(sub));

        Map<String, Object> status = assessmentService.getSubmissionStatus(ASSESSMENT_ID, 888L, student);

        assertNotNull(status);
        assertEquals(888L, status.get("submissionId"));
        assertEquals(ASSESSMENT_ID, status.get("assessmentId"));
        assertEquals("PASSED", status.get("status"));
        assertEquals(100.0, status.get("score"));
        assertEquals(5, status.get("totalTestCases"));
        assertEquals(5, status.get("totalPassed"));
    }

    @Test
    void getSubmissionStatusRejectsOtherStudent() {
        User otherStudent = User.builder()
                .userId(OTHER_STUDENT_ID)
                .email("other@example.com")
                .role(User.Role.STUDENT)
                .build();

        AssessmentSubmission sub = AssessmentSubmission.builder()
                .submissionId(888L)
                .assessment(assessment)
                .student(student)
                .status(AssessmentSubmission.SubmissionStatus.RUNNING)
                .build();

        when(submissionRepository.findById(888L)).thenReturn(Optional.of(sub));

        assertThrows(ResponseStatusException.class, () ->
                assessmentService.getSubmissionStatus(ASSESSMENT_ID, 888L, otherStudent));
    }
}
