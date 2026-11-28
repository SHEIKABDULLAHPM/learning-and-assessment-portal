package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.CreateCodeReviewRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.CodeReviewQuery;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.CodeReviewMessageRepository;
import com.miniprojects.learnandassessportal.repository.CodeReviewQueryRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The student-facing code-review request must only ever name the caller's OWN result.
 *
 * <p>Regression guard: {@code POST /api/code-reviews} took {@code resultId} straight from
 * the request body and loaded it with no ownership predicate. A student could therefore
 * name any result in the system, which</p>
 * <ul>
 *   <li>copied that student's score (total / max / percentage / pass) into the new review,
 *       disclosing another student's marks to the requester and to the instructor, and</li>
 *   <li>stamped {@code reviewStatus=REVIEW_REQUESTED} plus the requester's comment onto the
 *       VICTIM's result row and saved it — an unauthorised write to someone else's
 *       evaluation record.</li>
 * </ul>
 * <p>The sibling path {@code AssessmentService#submitCodeReviewRequest} already refused a
 * foreign result; this suite pins the same contract on the endpoint the UI actually uses.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CodeReviewStudentOwnershipTest {

    private static final Integer REQUESTER_ID = 5210;
    private static final Integer VICTIM_ID = 5211;
    private static final String REQUESTER_EMAIL = "requester@example.com";

    @Mock private CodeReviewQueryRepository reviewQueryRepository;
    @Mock private CodeReviewMessageRepository messageRepository;
    @Mock private UserRepository userRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseEnrollmentRepository enrollmentRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentResultRepository assessmentResultRepository;
    @Mock private AssessmentSubmissionRepository assessmentSubmissionRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

    @InjectMocks private CodeReviewService service;

    private User requester;
    private User victim;
    private User instructor;
    private Assessment assessment;

    @BeforeEach
    void setUp() {
        requester = User.builder().userId(REQUESTER_ID).email(REQUESTER_EMAIL)
                .role(User.Role.STUDENT).fullName("Requester").build();
        victim = User.builder().userId(VICTIM_ID).email("victim@example.com")
                .role(User.Role.STUDENT).fullName("Victim").build();
        instructor = User.builder().userId(2).email("instructor@example.com")
                .role(User.Role.INSTRUCTOR).fullName("Instructor").build();

        Course course = new Course();
        course.setCourseId(1);
        course.setTitle("Java");
        course.setInstructor(instructor);
        assessment = Assessment.builder().assessmentId(6098L).title("Final").course(course).build();

        when(userRepository.findByEmail(REQUESTER_EMAIL)).thenReturn(Optional.of(requester));
        when(assessmentRepository.findById(6098L)).thenReturn(Optional.of(assessment));
        when(assessmentSubmissionRepository
                .findByAssessment_AssessmentIdAndStudent_UserIdOrderBySubmittedAtDesc(any(), anyInt()))
                .thenReturn(java.util.List.of());
        when(reviewQueryRepository.save(any(CodeReviewQuery.class))).thenAnswer(inv -> {
            CodeReviewQuery q = inv.getArgument(0);
            if (q.getId() == null) {
                q.setId(77L);
            }
            return q;
        });
    }

    private CreateCodeReviewRequest reason(String text) {
        return CreateCodeReviewRequest.builder().reason(text).build();
    }

    @Test
    void aForeignResultIdIsRefusedAndNothingIsWritten() {
        AssessmentResult victims = AssessmentResult.builder().resultId(18L)
                .assessment(assessment).student(victim)
                .percentage(95.0d).totalScore(95.0d).maxScore(100.0d)
                .finalStatus(AssessmentResult.FinalStatus.CLEARED).build();
        when(assessmentResultRepository.findById(18L)).thenReturn(Optional.of(victims));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.createReviewQuery(
                        CreateCodeReviewRequest.builder().reason("Please explain").resultId(18L).build(),
                        REQUESTER_EMAIL));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        // The victim's evaluation record must be byte-for-byte untouched.
        assertEquals(AssessmentResult.ReviewStatus.PENDING, victims.getReviewStatus(),
                "a foreign result must not be marked REVIEW_REQUESTED");
        assertNull(victims.getStudentComment(), "a foreign result must not receive the requester's comment");
        verify(assessmentResultRepository, never()).save(any(AssessmentResult.class));
        verify(reviewQueryRepository, never()).save(any(CodeReviewQuery.class));
    }

    @Test
    void aMissingResultIdIsANotFoundRatherThanASilentEmptyReview() {
        when(assessmentResultRepository.findById(404L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.createReviewQuery(
                        CreateCodeReviewRequest.builder().reason("Please explain").resultId(404L).build(),
                        REQUESTER_EMAIL));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
        verify(reviewQueryRepository, never()).save(any(CodeReviewQuery.class));
    }

    @Test
    void theCallersOwnResultIsStillAccepted() {
        AssessmentResult own = AssessmentResult.builder().resultId(19L)
                .assessment(assessment).student(requester)
                .percentage(60.0d).totalScore(60.0d).maxScore(100.0d)
                .finalStatus(AssessmentResult.FinalStatus.CLEARED).build();
        when(assessmentResultRepository.findById(19L)).thenReturn(Optional.of(own));

        var response = service.createReviewQuery(
                CreateCodeReviewRequest.builder().reason("Why did I lose marks?").resultId(19L).build(),
                REQUESTER_EMAIL);

        assertEquals(77L, response.getId());
        assertEquals(AssessmentResult.ReviewStatus.REVIEW_REQUESTED, own.getReviewStatus());
        assertEquals("Why did I lose marks?", own.getStudentComment());
        ArgumentCaptor<CodeReviewQuery> captor = ArgumentCaptor.forClass(CodeReviewQuery.class);
        verify(reviewQueryRepository).save(captor.capture());
        assertEquals(REQUESTER_ID, captor.getValue().getStudent().getUserId());
        assertEquals(60.0d, captor.getValue().getTestPercentage(), 0.001);
        // The review still has to pass the ordinary student course-access gate.
        verify(authorizationPolicyService).assertCourseAccess(anyInt(), anyString());
    }

    @Test
    void aForeignAssessmentIdIsRefused() {
        when(assessmentResultRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(6098L, REQUESTER_ID))
                .thenReturn(Optional.empty());
        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You are not enrolled in this course"))
                .when(authorizationPolicyService).assertCourseAccess(1, REQUESTER_EMAIL);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.createReviewQuery(
                        CreateCodeReviewRequest.builder().reason("Review please").assessmentId(6098L).build(),
                        REQUESTER_EMAIL));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(reviewQueryRepository, never()).save(any(CodeReviewQuery.class));
    }
}
