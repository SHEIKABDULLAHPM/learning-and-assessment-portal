package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentCategoryRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionProgressRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentTypeRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotRepository;
import com.miniprojects.learnandassessportal.repository.CodeReviewMessageRepository;
import com.miniprojects.learnandassessportal.repository.CodeReviewQueryRepository;
import com.miniprojects.learnandassessportal.repository.CodingProfileRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.ExecutionJobRepository;
import com.miniprojects.learnandassessportal.repository.InstructorTypeAssignmentRepository;
import com.miniprojects.learnandassessportal.repository.LessonProgressRepository;
import com.miniprojects.learnandassessportal.repository.LevelProgressRepository;
import com.miniprojects.learnandassessportal.repository.PracticeProgressRepository;
import com.miniprojects.learnandassessportal.repository.PracticeSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.RefreshTokenRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.StudentLevelStatusHistoryRepository;
import com.miniprojects.learnandassessportal.repository.SystemSettingRepository;
import com.miniprojects.learnandassessportal.repository.TimeExtensionRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.AdminStudentManagementService;
import com.miniprojects.learnandassessportal.service.LevelProgressionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;

/**
 * Deleting an account must not fail because the person sat an exam.
 *
 * <p>{@code proctoring_sessions.attempt_id} — and {@code assessment_section_progress}
 * and {@code time_extensions}, which hang off the same attempt — are NO ACTION foreign
 * keys. The delete path used to remove {@code assessment_attempts} before the sessions
 * that reference them and never removed the section clocks at all, so
 * {@code DELETE /api/admin/users/{id}} answered <b>400 "violates a data constraint"</b>
 * for every student who had ever started a proctored assessment. Reproduced live before
 * the fix (FK 1451 on {@code FKpp93d1lkofebxgg9suvuvcnkb}).</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountDeletionCascadeTest {

    private static final Integer USER_ID = 76;

    @Mock private UserRepository userRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private CourseEnrollmentRepository courseEnrollmentRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private ProctoringSessionRepository proctoringSessionRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private AssessmentSubmissionRepository assessmentSubmissionRepository;
    @Mock private AssessmentResultRepository assessmentResultRepository;
    @Mock private AssessmentAttemptRepository assessmentAttemptRepository;
    @Mock private ProctoringViolationRepository proctoringViolationRepository;
    @Mock private CodingProfileRepository codingProfileRepository;
    @Mock private SystemSettingRepository systemSettingRepository;
    @Mock private AssessmentCategoryRepository categoryRepository;
    @Mock private AssessmentTypeRepository typeRepository;
    @Mock private InstructorTypeAssignmentRepository instructorTypeAssignmentRepository;
    @Mock private PracticeSubmissionRepository practiceSubmissionRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private BookingSlotRepository bookingSlotRepository;
    @Mock private LessonProgressRepository lessonProgressRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CourseLevelRepository courseLevelRepository;
    @Mock private LevelProgressRepository levelProgressRepository;
    @Mock private StudentLevelStatusHistoryRepository studentLevelStatusHistoryRepository;
    @Mock private LevelProgressionService levelProgressionService;
    @Mock private AdminStudentManagementService studentManagementService;
    @Mock private AssessmentAttendanceRepository assessmentAttendanceRepository;
    @Mock private ExecutionJobRepository executionJobRepository;
    @Mock private PracticeProgressRepository practiceProgressRepository;
    @Mock private CodeReviewQueryRepository codeReviewQueryRepository;
    @Mock private CodeReviewMessageRepository codeReviewMessageRepository;
    @Mock private AssessmentSectionProgressRepository assessmentSectionProgressRepository;
    @Mock private TimeExtensionRepository timeExtensionRepository;
    @Mock private com.miniprojects.learnandassessportal.repository.LegacyTableCleanupRepository legacyTableCleanupRepository;

    @InjectMocks private AdminController controller;

    @Test
    void everyAttemptChildGoesBeforeTheAttemptRows() {
        org.mockito.Mockito.when(userRepository.existsById(USER_ID)).thenReturn(true);
        org.mockito.Mockito.when(studentBookingRepository
                .findByStudent_UserIdAndStatusIn(org.mockito.ArgumentMatchers.eq(USER_ID),
                        org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(List.of());

        var response = controller.deleteUser(USER_ID);

        assertThat(response.getStatusCode().value()).isEqualTo(200);

        // The attempt rows are the parent of all three: section clocks, time extensions
        // and proctoring sessions each hold a NO ACTION key into them.
        InOrder attemptParents = inOrder(assessmentSectionProgressRepository,
                timeExtensionRepository, proctoringSessionRepository,
                assessmentAttemptRepository);
        attemptParents.verify(assessmentSectionProgressRepository)
                .deleteByAttempt_Student_UserId(USER_ID);
        attemptParents.verify(timeExtensionRepository).deleteByAttempt_Student_UserId(USER_ID);
        attemptParents.verify(proctoringSessionRepository).deleteByStudent_UserId(USER_ID);
        attemptParents.verify(assessmentAttemptRepository)
                .deleteByStudent_UserId(USER_ID);
    }

    @Test
    void theRetakeSelfReferenceIsClearedBeforeAnyAttemptIsDeleted() {
        org.mockito.Mockito.when(userRepository.existsById(USER_ID)).thenReturn(true);
        org.mockito.Mockito.when(studentBookingRepository
                .findByStudent_UserIdAndStatusIn(org.mockito.ArgumentMatchers.eq(USER_ID),
                        org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(List.of());

        controller.deleteUser(USER_ID);

        InOrder order = inOrder(assessmentAttemptRepository);
        order.verify(assessmentAttemptRepository).clearParentPointerByStudentId(USER_ID);
        order.verify(assessmentAttemptRepository)
                .deleteByStudent_UserId(USER_ID);
    }

    @Test
    void theUserRowIsDeletedLastSoItsRelationsCannotStrandTheDelete() {
        org.mockito.Mockito.when(userRepository.existsById(USER_ID)).thenReturn(true);
        org.mockito.Mockito.when(studentBookingRepository
                .findByStudent_UserIdAndStatusIn(org.mockito.ArgumentMatchers.eq(USER_ID),
                        org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(List.of());

        controller.deleteUser(USER_ID);

        InOrder order = inOrder(assessmentAttemptRepository, userRepository);
        order.verify(assessmentAttemptRepository)
                .deleteByStudent_UserId(USER_ID);
        order.verify(userRepository).deleteById(USER_ID);
    }
}
