package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseEnrollment;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.LevelProgress;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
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
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Regression tests for the module-visibility defect: the sequential unlock chain
 * must run over PUBLISHED levels only.
 *
 * <p>Draft levels are instructor workflow states that students cannot see or
 * complete. When they took part in the sequence, a published level that followed
 * one stayed LOCKED forever, so the instructor's modules were returned with an
 * empty lesson list — or a level published after enrollment was never released at
 * all. These tests pin the corrected semantics.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LevelPublicationProgressionTest {

    private static final Integer COURSE_ID = 1;
    private static final Integer STUDENT_ID = 61;
    private static final Long DRAFT_LEVEL_ID = 101L;
    private static final Long FIRST_PUBLISHED_ID = 102L;
    private static final Long SECOND_PUBLISHED_ID = 103L;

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
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentResultRepository assessmentResultRepository;
    @Mock private AssessmentAttemptRepository assessmentAttemptRepository;
    @Mock private AssessmentAttendanceRepository assessmentAttendanceRepository;
    @Mock private BookingNoticeService bookingNoticeService;

    @InjectMocks private LevelProgressionService levelProgressionService;

    @Test
    void enrollmentStartsAtTheFirstPublishedLevelAndSkipsLeadingDrafts() {
        CourseLevel draft = level(DRAFT_LEVEL_ID, 1, CourseLevel.LevelStatus.DRAFT);
        CourseLevel published = level(FIRST_PUBLISHED_ID, 2, CourseLevel.LevelStatus.PUBLISHED);
        when(courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(COURSE_ID))
                .thenReturn(List.of(draft, published));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(user()));
        when(levelProgressRepository.existsByLevel_LevelIdAndStudent_UserId(any(), any())).thenReturn(false);
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        levelProgressionService.initializeCourseProgress(COURSE_ID, STUDENT_ID);

        ArgumentCaptor<LevelProgress> saved = ArgumentCaptor.forClass(LevelProgress.class);
        verify(levelProgressRepository, org.mockito.Mockito.times(2)).save(saved.capture());
        LevelProgress draftRow = saved.getAllValues().stream()
                .filter(p -> p.getLevel().getLevelId().equals(DRAFT_LEVEL_ID)).findFirst().orElseThrow();
        LevelProgress publishedRow = saved.getAllValues().stream()
                .filter(p -> p.getLevel().getLevelId().equals(FIRST_PUBLISHED_ID)).findFirst().orElseThrow();

        assertEquals(LevelProgress.LevelOverallStatus.LOCKED, draftRow.getLevelStatus(),
                "an unpublished level is never a student entry point");
        assertEquals(LevelProgress.LevelOverallStatus.AVAILABLE, publishedRow.getLevelStatus(),
                "the first PUBLISHED level must be reachable even when a draft level precedes it");
    }

    @Test
    void aPublishedLevelAddedAfterEnrollmentIsReleasedWhenEarlierPublishedLevelsAreComplete() {
        CourseLevel first = level(FIRST_PUBLISHED_ID, 1, CourseLevel.LevelStatus.PUBLISHED);
        CourseLevel second = level(SECOND_PUBLISHED_ID, 2, CourseLevel.LevelStatus.PUBLISHED);
        when(courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(COURSE_ID))
                .thenReturn(List.of(first, second));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(user()));
        when(levelProgressRepository.existsByLevel_LevelIdAndStudent_UserId(any(), any())).thenReturn(true);

        LevelProgress completed = progress(first, LevelProgress.LevelOverallStatus.COMPLETED,
                LevelProgress.ProgressStatus.CLEARED);
        LevelProgress locked = progress(second, LevelProgress.LevelOverallStatus.LOCKED,
                LevelProgress.ProgressStatus.NOT_CLEARED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(FIRST_PUBLISHED_ID, STUDENT_ID))
                .thenReturn(Optional.of(completed));
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(SECOND_PUBLISHED_ID, STUDENT_ID))
                .thenReturn(Optional.of(locked));
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        levelProgressionService.ensureCourseProgress(COURSE_ID, STUDENT_ID);

        assertEquals(LevelProgress.LevelOverallStatus.AVAILABLE, locked.getLevelStatus(),
                "a level added/published after the student finished the earlier levels must become reachable");
        assertEquals(LevelProgress.LevelOverallStatus.COMPLETED, completed.getLevelStatus(),
                "an already completed level is never downgraded");
    }

    @Test
    void aBlockedLevelIsNeverReleasedByTheSequentialReconciliation() {
        CourseLevel first = level(FIRST_PUBLISHED_ID, 1, CourseLevel.LevelStatus.PUBLISHED);
        when(courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(COURSE_ID))
                .thenReturn(List.of(first));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(user()));
        when(levelProgressRepository.existsByLevel_LevelIdAndStudent_UserId(any(), any())).thenReturn(true);
        LevelProgress blocked = progress(first, LevelProgress.LevelOverallStatus.LOCKED,
                LevelProgress.ProgressStatus.BLOCKED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(FIRST_PUBLISHED_ID, STUDENT_ID))
                .thenReturn(Optional.of(blocked));

        levelProgressionService.ensureCourseProgress(COURSE_ID, STUDENT_ID);

        assertEquals(LevelProgress.LevelOverallStatus.LOCKED, blocked.getLevelStatus());
        verify(levelProgressRepository, never()).save(any(LevelProgress.class));
    }

    @Test
    void publishingALevelReconcilesEveryEnrolledStudent() {
        CourseLevel published = level(FIRST_PUBLISHED_ID, 1, CourseLevel.LevelStatus.PUBLISHED);
        published.setCourse(course());
        when(courseLevelRepository.findById(FIRST_PUBLISHED_ID)).thenReturn(Optional.of(published));
        when(courseLevelRepository.save(any(CourseLevel.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(COURSE_ID))
                .thenReturn(List.of(published));
        CourseEnrollment enrollment = new CourseEnrollment();
        enrollment.setStudent(user());
        when(courseEnrollmentRepository.findByCourse_CourseId(COURSE_ID)).thenReturn(List.of(enrollment));
        when(userRepository.findById(STUDENT_ID)).thenReturn(Optional.of(user()));
        when(levelProgressRepository.existsByLevel_LevelIdAndStudent_UserId(any(), any())).thenReturn(false);
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        levelProgressionService.updateLevelStatus(FIRST_PUBLISHED_ID, CourseLevel.LevelStatus.PUBLISHED);

        ArgumentCaptor<LevelProgress> saved = ArgumentCaptor.forClass(LevelProgress.class);
        verify(levelProgressRepository).save(saved.capture());
        assertEquals(LevelProgress.LevelOverallStatus.AVAILABLE, saved.getValue().getLevelStatus(),
                "publishing must immediately make the level reachable for students who enrolled before it existed");
    }

    @Test
    void passingALevelUnlocksTheNextPublishedLevelAcrossDraftGaps() {
        CourseLevel completedLevel = level(FIRST_PUBLISHED_ID, 1, CourseLevel.LevelStatus.PUBLISHED);
        completedLevel.setCourse(course());
        CourseLevel draft = level(DRAFT_LEVEL_ID, 2, CourseLevel.LevelStatus.DRAFT);
        CourseLevel nextPublished = level(SECOND_PUBLISHED_ID, 3, CourseLevel.LevelStatus.PUBLISHED);
        when(courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(COURSE_ID))
                .thenReturn(List.of(completedLevel, draft, nextPublished));
        when(courseLevelRepository.findById(FIRST_PUBLISHED_ID)).thenReturn(Optional.of(completedLevel));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(any(), any())).thenReturn(true);
        LevelProgress current = progress(completedLevel, LevelProgress.LevelOverallStatus.IN_PROGRESS,
                LevelProgress.ProgressStatus.NOT_CLEARED);
        current.setAssessmentStatus(LevelProgress.AssessmentStatus.SUBMITTED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(FIRST_PUBLISHED_ID, STUDENT_ID))
                .thenReturn(Optional.of(current));
        LevelProgress nextRow = progress(nextPublished, LevelProgress.LevelOverallStatus.LOCKED,
                LevelProgress.ProgressStatus.NOT_CLEARED);
        when(levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(SECOND_PUBLISHED_ID, STUDENT_ID))
                .thenReturn(Optional.of(nextRow));
        when(levelProgressRepository.save(any(LevelProgress.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        levelProgressionService.evaluateLevelAssessment(STUDENT_ID, FIRST_PUBLISHED_ID, true);

        assertEquals(LevelProgress.LevelOverallStatus.AVAILABLE, nextRow.getLevelStatus(),
                "the draft level between them must not block the next published level");
    }

    // ─── helpers ───────────────────────────────────────────────────────

    private static Course course() {
        Course course = new Course();
        course.setCourseId(COURSE_ID);
        return course;
    }

    private static CourseLevel level(Long levelId, int levelNumber, CourseLevel.LevelStatus status) {
        return CourseLevel.builder()
                .levelId(levelId)
                .levelNumber(levelNumber)
                .status(status)
                .build();
    }

    private static User user() {
        return User.builder().userId(STUDENT_ID).build();
    }

    private static LevelProgress progress(CourseLevel level,
                                          LevelProgress.LevelOverallStatus levelStatus,
                                          LevelProgress.ProgressStatus progressStatus) {
        return LevelProgress.builder()
                .level(level)
                .course(course())
                .student(user())
                .levelStatus(levelStatus)
                .progressStatus(progressStatus)
                .assessmentStatus(LevelProgress.AssessmentStatus.ELIGIBLE)
                .currentAttemptCycle(1)
                .currentCycleAttemptCount(0)
                .totalAttemptCount(0)
                .build();
    }
}
