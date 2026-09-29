package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseEnrollment;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.LevelProgress;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.LessonProgressRepository;
import com.miniprojects.learnandassessportal.repository.LevelProgressRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.StudentLevelStatusHistoryRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression tests for level-progression integrity: a level's outcome must never be
 * silently reverted.
 *
 * <p>Two defects are covered.</p>
 * <ul>
 *   <li>A late/duplicated FAILED result for a level that is already COMPLETED used to
 *       flip it back to IN_PROGRESS, wiping its place in the course and leaving a stale
 *       completion timestamp — the student could redo a level they had already passed.</li>
 *   <li>Passing a LEVEL-LINKED assessment used to mark the whole COURSE enrollment
 *       complete, so the course read as finished after the first level. Only the final
 *       level may complete the enrollment.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LevelProgressionIntegrityTest {

    private static final Integer STUDENT_ID = 5266;
    private static final Long LEVEL_ID = 11001L;

    @Mock private LevelProgressRepository levelProgressRepository;
    @Mock private CourseLevelRepository courseLevelRepository;
    @Mock private CourseEnrollmentRepository courseEnrollmentRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private StudentLevelStatusHistoryRepository statusHistoryRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private ModuleRepository moduleRepository;
    @Mock private LessonProgressRepository lessonProgressRepository;
    @Mock private QuizRepository quizRepository;
    @Mock private QuizAttemptRepository quizAttemptRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private LevelProgressionService levelProgressionService;

    @Test
    void aLateFailureDoesNotReopenAnAlreadyCompletedLevel() {
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.COMPLETED,
                LevelProgress.ProgressStatus.CLEARED, LevelProgress.AssessmentStatus.PASSED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(any(), any()))
                .thenReturn(true);
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LevelProgress result = levelProgressionService.evaluateLevelAssessment(STUDENT_ID, LEVEL_ID, false);

        // Untouched: still completed, and no compensating write at all.
        assertEquals(LevelProgress.LevelOverallStatus.COMPLETED, result.getLevelStatus());
        assertEquals(LevelProgress.ProgressStatus.CLEARED, result.getProgressStatus());
        assertEquals(LevelProgress.AssessmentStatus.PASSED, result.getAssessmentStatus());
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
        // The next level must not be re-unlocked / re-completed either.
        verify(courseLevelRepository, never())
                .findByCourse_CourseIdAndLevelNumber(any(), anyInt());
    }

    @Test
    void aFailureNeverUnblocksABlockedLevel() {
        // A BLOCKED level is rejected by the access check before any decision runs, so
        // the failure cannot even reach the progression writes.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.BLOCKED, LevelProgress.AssessmentStatus.BOOKED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));

        assertThrows(ResponseStatusException.class,
                () -> levelProgressionService.evaluateLevelAssessment(STUDENT_ID, LEVEL_ID, false));
        assertEquals(LevelProgress.ProgressStatus.BLOCKED, progress.getProgressStatus());
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
    }

    @Test
    void aFailureOnAnOpenLevelReopensItForTheNextCycle() {
        // The normal, intended behaviour must be preserved: an in-progress level with
        // attempts left goes back to ELIGIBLE so the student can re-book.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.SUBMITTED);
        progress.setCurrentCycleAttemptCount(1);
        CourseLevel level = level(1, 3); // attemptLimit 3, course has a next level
        progress.setLevel(level);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(any(), any()))
                .thenReturn(true);
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LevelProgress result = levelProgressionService.evaluateLevelAssessment(STUDENT_ID, LEVEL_ID, false);

        assertEquals(LevelProgress.AssessmentStatus.ELIGIBLE, result.getAssessmentStatus());
        assertEquals(LevelProgress.LevelOverallStatus.IN_PROGRESS, result.getLevelStatus());
    }

    @Test
    void clearingANonFinalLevelLeavesTheCourseEnrollmentOpen() {
        // Passing level 1 of 3 must NOT complete the course.
        Course course = new Course();
        course.setCourseId(1);
        CourseLevel level = level(1, 3);
        level.setCourse(course);
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.SUBMITTED);
        progress.setLevel(level);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(any(), any()))
                .thenReturn(true);
        when(courseLevelRepository.findByCourse_CourseIdAndLevelNumber(1, 2))
                .thenReturn(Optional.of(level(2, 3)));
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LevelProgress result = levelProgressionService.evaluateLevelAssessment(STUDENT_ID, LEVEL_ID, true);

        assertEquals(LevelProgress.LevelOverallStatus.COMPLETED, result.getLevelStatus());
        assertEquals(LevelProgress.AssessmentStatus.PASSED, result.getAssessmentStatus());
        verify(courseEnrollmentRepository, never())
                .findByCourse_CourseIdAndStudent_UserId(any(), any());
    }

    @Test
    void clearingTheFinalLevelCompletesTheCourseEnrollment() {
        Course course = new Course();
        course.setCourseId(1);
        CourseLevel level = level(3, 3); // final level — no level 4
        level.setCourse(course);
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.SUBMITTED);
        progress.setLevel(level);
        CourseEnrollment enrollment = new CourseEnrollment();
        enrollment.setCompleted(false);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(any(), any()))
                .thenReturn(true);
        when(courseLevelRepository.findByCourse_CourseIdAndLevelNumber(1, 4)).thenReturn(Optional.empty());
        when(courseEnrollmentRepository.findByCourse_CourseIdAndStudent_UserId(1, STUDENT_ID))
                .thenReturn(Optional.of(enrollment));
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(courseEnrollmentRepository.save(any(CourseEnrollment.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        levelProgressionService.evaluateLevelAssessment(STUDENT_ID, LEVEL_ID, true);

        verify(courseEnrollmentRepository).save(any(CourseEnrollment.class));
    }

    @Test
    void reconcileNeverDowngradesASettledLevel() {
        // A BOOKED assessmentStatus on a completed level is contradictory data, but the
        // reconciliation read must not "fix" it by reopening the level.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.COMPLETED,
                LevelProgress.ProgressStatus.CLEARED, LevelProgress.AssessmentStatus.BOOKED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));

        LevelProgress result = levelProgressionService.reconcileBookedAssessmentStatus(STUDENT_ID, LEVEL_ID);

        assertEquals(LevelProgress.AssessmentStatus.BOOKED, result.getAssessmentStatus());
        assertEquals(LevelProgress.LevelOverallStatus.COMPLETED, result.getLevelStatus());
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
    }

    @Test
    void reconcileRestoresEligibleWhenAStaleBookingIsGone() {
        // The original purpose: a BOOKED status with no surviving booking leaves the
        // student stuck, so it must fall back to ELIGIBLE and allow a re-book.
        LevelProgress progress = progress(LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED, LevelProgress.AssessmentStatus.BOOKED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.of(progress));
        when(studentBookingRepository.findActiveBookingsForLevel(any(), any(), any()))
                .thenReturn(java.util.List.of());
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        LevelProgress result = levelProgressionService.reconcileBookedAssessmentStatus(STUDENT_ID, LEVEL_ID);

        assertEquals(LevelProgress.AssessmentStatus.ELIGIBLE, result.getAssessmentStatus());
        verify(levelProgressRepository).save(any(LevelProgress.class));
    }

    @Test
    void reconcileReturnsNullWhenTheStudentHasNoProgressForTheLevel() {
        // A reconcile is a best-effort consistency pass. A student with no progress row
        // has nothing to reconcile, so it must return null instead of throwing -- a throw
        // here marks the caller's shared transaction rollback-only and turns a successful
        // booking cancel/expire into a 500.
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(LEVEL_ID, STUDENT_ID))
                .thenReturn(Optional.empty());

        LevelProgress result = levelProgressionService.reconcileBookedAssessmentStatus(STUDENT_ID, LEVEL_ID);

        assertNull(result, "no progress row must yield null, not an exception");
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
        verify(studentBookingRepository, never()).findActiveBookingsForLevel(any(), any(), any());
    }

    // ─── helpers ───────────────────────────────────────────────────

    private static CourseLevel level(int levelNumber, int attemptLimit) {
        return CourseLevel.builder()
                .levelId(LEVEL_ID)
                .levelNumber(levelNumber)
                .attemptLimit(attemptLimit)
                .build();
    }

    private static LevelProgress progress(
            LevelProgress.LevelOverallStatus levelStatus,
            LevelProgress.ProgressStatus progressStatus,
            LevelProgress.AssessmentStatus assessmentStatus) {
        Course course = new Course();
        course.setCourseId(1);
        CourseLevel level = level(1, 3);
        level.setCourse(course);
        return LevelProgress.builder()
                .level(level)
                .course(course)
                .student(com.miniprojects.learnandassessportal.model.User.builder()
                        .userId(STUDENT_ID).build())
                .levelStatus(levelStatus)
                .progressStatus(progressStatus)
                .assessmentStatus(assessmentStatus)
                .currentAttemptCycle(1)
                .currentCycleAttemptCount(0)
                .totalAttemptCount(0)
                .updatedAt(LocalDateTime.now())
                .build();
    }
}
