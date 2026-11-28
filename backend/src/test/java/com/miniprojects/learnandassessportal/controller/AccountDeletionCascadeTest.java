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
    @Mock private com.miniprojects.learnandassessportal.repository.AuditEventRepository auditEventRepository;
    @Mock private com.miniprojects.learnandassessportal.service.AdminAuditRecorder adminAuditRecorder;

    @InjectMocks private AdminController controller;

    private void stubDeletableStudent() {
        com.miniprojects.learnandassessportal.model.User target =
                new com.miniprojects.learnandassessportal.model.User();
        target.setUserId(USER_ID);
        target.setEmail("deletable.student@example.com");
        target.setFullName("Deletable Student");
        target.setRole(com.miniprojects.learnandassessportal.model.User.Role.STUDENT);
        target.setAccountStatus(com.miniprojects.learnandassessportal.model.User.AccountStatus.ACTIVE);
        org.mockito.Mockito.when(userRepository.findById(USER_ID))
                .thenReturn(java.util.Optional.of(target));
        // ADM-01: the delete refuses up front while the user still owns records, so the
        // happy path must prove no course/assessment is owned.
        org.mockito.Mockito.when(courseRepository.findByInstructor_UserId(USER_ID))
                .thenReturn(List.of());
        org.mockito.Mockito.when(assessmentRepository.findByInstructor_UserId(USER_ID))
                .thenReturn(List.of());
        org.mockito.Mockito.when(studentBookingRepository
                .findByStudent_UserIdAndStatusIn(org.mockito.ArgumentMatchers.eq(USER_ID),
                        org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(List.of());
    }

    @Test
    void everyAttemptChildGoesBeforeTheAttemptRows() {
        stubDeletableStudent();

        var response = controller.deleteUser(USER_ID, null);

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
        stubDeletableStudent();

        controller.deleteUser(USER_ID, null);

        InOrder order = inOrder(assessmentAttemptRepository);
        order.verify(assessmentAttemptRepository).clearParentPointerByStudentId(USER_ID);
        order.verify(assessmentAttemptRepository)
                .deleteByStudent_UserId(USER_ID);
    }

    @Test
    void theUserRowIsDeletedLastSoItsRelationsCannotStrandTheDelete() {
        stubDeletableStudent();

        controller.deleteUser(USER_ID, null);

        InOrder order = inOrder(assessmentAttemptRepository, userRepository);
        order.verify(assessmentAttemptRepository)
                .deleteByStudent_UserId(USER_ID);
        order.verify(userRepository).deleteById(USER_ID);
    }

    // ─── ADM-01 / ADM-02: refuse loudly instead of failing on a NOT NULL update ──

    @Test
    void anOwnerIsRefusedAndNothingIsDeleted() {
        stubDeletableStudent();
        com.miniprojects.learnandassessportal.model.Course course =
                new com.miniprojects.learnandassessportal.model.Course();
        course.setCourseId(7);
        course.setTitle("Owned Course");
        org.mockito.Mockito.when(courseRepository.findByInstructor_UserId(USER_ID))
                .thenReturn(List.of(course));

        org.springframework.web.server.ResponseStatusException ex =
                org.junit.jupiter.api.Assertions.assertThrows(
                        org.springframework.web.server.ResponseStatusException.class,
                        () -> controller.deleteUser(USER_ID, null));

        assertThat(ex.getStatusCode().value()).isEqualTo(409);
        assertThat(ex.getReason()).contains("still owns 1 course(s)");
        // The refusal must happen before ANY dependent row is touched.
        org.mockito.Mockito.verify(refreshTokenRepository, org.mockito.Mockito.never())
                .deleteByUser_UserId(USER_ID);
        org.mockito.Mockito.verify(userRepository, org.mockito.Mockito.never()).deleteById(USER_ID);
    }

    @Test
    void deletingYourOwnAccountIsRefused() {
        stubDeletableStudent();
        org.springframework.security.core.userdetails.UserDetails self =
                org.springframework.security.core.userdetails.User
                        .withUsername("deletable.student@example.com").password("x").roles("ADMIN").build();
        com.miniprojects.learnandassessportal.model.User actor =
                new com.miniprojects.learnandassessportal.model.User();
        actor.setUserId(USER_ID);
        actor.setEmail("deletable.student@example.com");
        org.mockito.Mockito.when(userRepository.findByEmail("deletable.student@example.com"))
                .thenReturn(java.util.Optional.of(actor));

        org.springframework.web.server.ResponseStatusException ex =
                org.junit.jupiter.api.Assertions.assertThrows(
                        org.springframework.web.server.ResponseStatusException.class,
                        () -> controller.deleteUser(USER_ID, self));

        assertThat(ex.getStatusCode().value()).isEqualTo(409);
        assertThat(ex.getReason()).contains("cannot delete your own account");
        org.mockito.Mockito.verify(userRepository, org.mockito.Mockito.never()).deleteById(USER_ID);
    }

    @Test
    void theLastActiveAdministratorCannotBeDeleted() {
        stubDeletableStudent();
        com.miniprojects.learnandassessportal.model.User target =
                new com.miniprojects.learnandassessportal.model.User();
        target.setUserId(USER_ID);
        target.setEmail("deletable.student@example.com");
        target.setFullName("Only Admin");
        target.setRole(com.miniprojects.learnandassessportal.model.User.Role.ADMIN);
        target.setAccountStatus(com.miniprojects.learnandassessportal.model.User.AccountStatus.ACTIVE);
        org.mockito.Mockito.when(userRepository.findById(USER_ID))
                .thenReturn(java.util.Optional.of(target));
        org.mockito.Mockito.when(userRepository.countByRoleAndAccountStatus(
                com.miniprojects.learnandassessportal.model.User.Role.ADMIN,
                com.miniprojects.learnandassessportal.model.User.AccountStatus.ACTIVE))
                .thenReturn(1L);

        org.springframework.web.server.ResponseStatusException ex =
                org.junit.jupiter.api.Assertions.assertThrows(
                        org.springframework.web.server.ResponseStatusException.class,
                        () -> controller.deleteUser(USER_ID, null));

        assertThat(ex.getStatusCode().value()).isEqualTo(409);
        assertThat(ex.getReason()).contains("last active administrator");
        org.mockito.Mockito.verify(userRepository, org.mockito.Mockito.never()).deleteById(USER_ID);
    }

    @Test
    void bulkDeleteDeletesSelectedUsers() {
        stubDeletableStudent();
        int secondId = 77;
        com.miniprojects.learnandassessportal.model.User secondUser =
                new com.miniprojects.learnandassessportal.model.User();
        secondUser.setUserId(secondId);
        secondUser.setEmail("second.student@example.com");
        secondUser.setFullName("Second Student");
        secondUser.setRole(com.miniprojects.learnandassessportal.model.User.Role.STUDENT);
        secondUser.setAccountStatus(com.miniprojects.learnandassessportal.model.User.AccountStatus.ACTIVE);
        org.mockito.Mockito.when(userRepository.findById(secondId))
                .thenReturn(java.util.Optional.of(secondUser));
        org.mockito.Mockito.when(courseRepository.findByInstructor_UserId(secondId))
                .thenReturn(List.of());
        org.mockito.Mockito.when(assessmentRepository.findByInstructor_UserId(secondId))
                .thenReturn(List.of());

        var res = controller.bulkDeleteUsers(java.util.Map.of("userIds", List.of(USER_ID, secondId)), null);
        assertThat(res.getStatusCode().value()).isEqualTo(200);

        org.mockito.Mockito.verify(userRepository).deleteById(USER_ID);
        org.mockito.Mockito.verify(userRepository).deleteById(secondId);
    }

    @Test
    void bulkDeleteRefusesSelfAndSkipsCourseOwners() {
        stubDeletableStudent();
        org.springframework.security.core.userdetails.UserDetails self =
                org.springframework.security.core.userdetails.User
                        .withUsername("admin@example.com").password("x").roles("ADMIN").build();
        com.miniprojects.learnandassessportal.model.User actor =
                new com.miniprojects.learnandassessportal.model.User();
        actor.setUserId(1);
        actor.setEmail("admin@example.com");
        org.mockito.Mockito.when(userRepository.findByEmail("admin@example.com"))
                .thenReturn(java.util.Optional.of(actor));

        int ownerId = 78;
        com.miniprojects.learnandassessportal.model.User owner =
                new com.miniprojects.learnandassessportal.model.User();
        owner.setUserId(ownerId);
        owner.setEmail("owner@example.com");
        owner.setFullName("Course Owner");
        org.mockito.Mockito.when(userRepository.findById(ownerId))
                .thenReturn(java.util.Optional.of(owner));
        com.miniprojects.learnandassessportal.model.Course course =
                new com.miniprojects.learnandassessportal.model.Course();
        course.setCourseId(99);
        course.setTitle("Owned Course");
        org.mockito.Mockito.when(courseRepository.findByInstructor_UserId(ownerId))
                .thenReturn(List.of(course));

        var res = controller.bulkDeleteUsers(
                java.util.Map.of("userIds", List.of(USER_ID, 1, ownerId)), self);
        assertThat(res.getStatusCode().value()).isEqualTo(200);

        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> body = (java.util.Map<String, Object>) res.getBody();
        assertThat(body.get("deletedCount")).isEqualTo(1);
        assertThat(body.get("failedCount")).isEqualTo(2);

        org.mockito.Mockito.verify(userRepository).deleteById(USER_ID);
        org.mockito.Mockito.verify(userRepository, org.mockito.Mockito.never()).deleteById(1);
        org.mockito.Mockito.verify(userRepository, org.mockito.Mockito.never()).deleteById(ownerId);
    }
}
