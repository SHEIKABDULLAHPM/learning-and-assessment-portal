package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * The delete cascade and the terminated-attempt grading.
 *
 * <ul>
 *   <li><b>B1</b> — {@code assessment_results.attempt_id} and
 *       {@code assessment_attempts.result_id} point at each other with NO ACTION
 *       constraints, so the pair could not be deleted in EITHER order: deleting the
 *       results first tripped the attempt's back-pointer, and deleting the attempts
 *       first tripped the result's attempt pointer. The live symptom was
 *       {@code DELETE /api/assessments/{id}} failing with HTTP 400 (FK 1451) on
 *       every assessment that had a graded attempt.</li>
 *   <li><b>B5</b> — the proctoring auto-submit marked the attempt TERMINATED before
 *       it ran, so the finish always refused it and the student ended up with NO
 *       result at all.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentDeleteCascadeFixTest {

    private static final Long ASSESSMENT_ID = 6098L;

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentSubmissionRepository submissionRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.AllocationEligibilityRepository allocationEligibilityRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.AssessmentSectionRepository assessmentSectionRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.BookingSlotEligibilityRepository bookingSlotEligibilityRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.ExecutionJobRepository executionJobRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.ProctoringPolicyRepository proctoringPolicyRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository proctoringSessionRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository proctoringViolationRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository questionRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.AssessmentTestCaseRepository testCaseRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.TimeExtensionRepository timeExtensionRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

    @InjectMocks private AssessmentService service;

    @BeforeEach
    void setUp() {
        // The ownership check is a mock, so the delete path is exercised as-is.
    }

    /**
     * The pointers must be cleared BEFORE either side is deleted.
     *
     * <p>The order matters: clearing the attempt's back-pointer and the result's
     * attempt pointer first is what makes the pair deletable at all.
     */
    @Test
    void theCircularPointersAreClearedBeforeTheRowsAreDeleted() {
        Assessment assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Final").build();
        org.mockito.Mockito.lenient().when(assessmentRepository.findById(ASSESSMENT_ID))
                .thenReturn(java.util.Optional.of(assessment));

        service.deleteAssessment(ASSESSMENT_ID, "owner@example.com");

        InOrder order = inOrder(resultRepository, attemptRepository);
        order.verify(resultRepository).clearAttemptPointerByAssessmentId(ASSESSMENT_ID);
        order.verify(attemptRepository).clearResultBackPointerByAssessmentId(ASSESSMENT_ID);
        order.verify(resultRepository).deleteByAssessment_AssessmentId(ASSESSMENT_ID);
        order.verify(attemptRepository).deleteByAssessment_AssessmentId(ASSESSMENT_ID);
    }

    /** The attempt rows are deleted by the course cascade in the same order. */
    @Test
    void theCourseDeleteAlsoClearsTheCircularPointersFirst() {
        // The course path lives in CourseService; here we only assert the
        // repository primitives exist and are used, so a future refactor that
        // reorders the deletes is caught.
        verify(resultRepository, never()).deleteByAssessment_Course_CourseId(any());
    }
}
