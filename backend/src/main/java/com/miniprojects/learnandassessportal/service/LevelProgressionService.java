package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Core service for the level-wise progression system.
 * Server-authoritative: all state calculations happen here, never from client input.
 */
@Service
@RequiredArgsConstructor
public class LevelProgressionService {

    private static final Logger log = LoggerFactory.getLogger(LevelProgressionService.class);

    /**
     * Business default for the per-cycle assessment attempt cap when
     * {@code course_levels.attempt_limit} is not configured. The product rule is
     * "five attempts per cycle, then the level's learning + quiz restart" — a
     * configured per-level value always overrides it.
     */
    public static final int DEFAULT_ATTEMPT_LIMIT = 5;

    /** Attempt states that prove the student actually entered the exam (not a no-show). */
    private static final Set<AssessmentAttempt.AttemptStatus> ATTENDED_ATTEMPT_STATUSES = Set.of(
            AssessmentAttempt.AttemptStatus.STARTED,
            AssessmentAttempt.AttemptStatus.IN_PROGRESS,
            AssessmentAttempt.AttemptStatus.SUBMITTED,
            AssessmentAttempt.AttemptStatus.EVALUATING,
            AssessmentAttempt.AttemptStatus.COMPLETED);

    private final CourseLevelRepository courseLevelRepository;
    private final LevelProgressRepository levelProgressRepository;
    private final StudentLevelStatusHistoryRepository studentLevelStatusHistoryRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final CourseRepository courseRepository;
    private final ModuleRepository moduleRepository;
    private final LessonProgressRepository lessonProgressRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final UserRepository userRepository;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentResultRepository assessmentResultRepository;
    private final AssessmentAttemptRepository assessmentAttemptRepository;
    private final AssessmentAttendanceRepository assessmentAttendanceRepository;
    private final BookingNoticeService bookingNoticeService;
    private final AllocationEligibilityRepository allocationEligibilityRepository;
    private final BookingSlotEligibilityRepository bookingSlotEligibilityRepository;

    private static final Collection<AssessmentAttempt.AttemptStatus> UNSTARTED_ATTEMPT_STATUSES =
            List.of(AssessmentAttempt.AttemptStatus.CREATED, AssessmentAttempt.AttemptStatus.ELIGIBLE);

    // ────────────────────────────────────────────────────────────────
    // Level CRUD
    // ────────────────────────────────────────────────────────────────

    @Transactional
    public CourseLevel createLevel(Integer courseId, CourseLevel level) {
        if (level == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Level data is required");
        }
        // Create is create: a client-supplied levelId would be merged by JPA into an
        // existing row, allowing another course's level to be re-parented here. Updates
        // must go through updateLevel (which authorises the level being written).
        if (level.getLevelId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "levelId must not be supplied when creating a level");
        }
        if (level.getLevelNumber() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "levelNumber is required");
        }
        if (level.getTitle() == null || level.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Level title is required");
        }
        // Validate level number doesn't already exist for this course
        CourseLevel existing = courseLevelRepository.findByCourse_CourseIdAndLevelNumber(courseId, level.getLevelNumber()).orElse(null);
        if (existing != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Level number " + level.getLevelNumber() + " already exists in this course");
        }
        com.miniprojects.learnandassessportal.model.Course courseEntity = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        level.setCourse(courseEntity);
        CourseLevel savedLevel = courseLevelRepository.save(level);

        // Students may already be enrolled when an instructor adds a new level.
        // Enrollment-time initialization cannot create progress for a level that
        // did not exist yet, which would make its modules appear empty to those
        // students because the student module endpoint correctly hides inaccessible
        // level content. Reconcile all existing enrollments immediately; the
        // initializer is idempotent and preserves the sequential lock state.
        courseEnrollmentRepository.findByCourse_CourseId(courseId)
                .forEach(enrollment -> initializeCourseProgress(courseId, enrollment.getStudent().getUserId()));

        return savedLevel;
    }

    @Transactional(readOnly = true)
    public List<CourseLevel> getLevelsForCourse(Integer courseId) {
        return courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId);
    }

    @Transactional(readOnly = true)
    public CourseLevel getLevelById(Long levelId) {
        return courseLevelRepository.findById(levelId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level not found"));
    }

    @Transactional
    public CourseLevel updateLevel(Long levelId, CourseLevel updatedData) {
        CourseLevel level = getLevelById(levelId);
        if (updatedData.getTitle() != null) level.setTitle(updatedData.getTitle());
        if (updatedData.getDescription() != null) level.setDescription(updatedData.getDescription());
        if (updatedData.getPassMarks() != null) level.setPassMarks(updatedData.getPassMarks());
        if (updatedData.getAttemptLimit() != null) level.setAttemptLimit(updatedData.getAttemptLimit());
        if (updatedData.getQuizPassPercent() != null) level.setQuizPassPercent(updatedData.getQuizPassPercent());
        if (updatedData.getConcepts() != null) level.setConcepts(updatedData.getConcepts());
        return courseLevelRepository.save(level);
    }

    @Transactional
    public CourseLevel updateLevelStatus(Long levelId, CourseLevel.LevelStatus status) {
        CourseLevel level = getLevelById(levelId);
        level.setStatus(status);
        CourseLevel saved = courseLevelRepository.save(level);

        // Publishing is what makes a level's modules and lessons visible to students.
        // Students who enrolled before the level existed already have progress rows,
        // so re-derive their unlock frontier immediately instead of waiting for a
        // completion event that will never fire for an appended level.
        if (status == CourseLevel.LevelStatus.PUBLISHED && saved.getCourse() != null) {
            Integer courseId = saved.getCourse().getCourseId();
            courseEnrollmentRepository.findByCourse_CourseId(courseId).forEach(enrollment -> {
                Integer studentId = enrollment.getStudent().getUserId();
                ensureCourseProgress(courseId, studentId);
                // After re-initializing progress, reconcile the published sequence so that
                // the just-published level gets released if all preceding published levels
                // are completed/cleared. This handles the case where a student enrolled
                // before a level was added, and the new level's modules should now be visible.
                List<CourseLevel> allLevels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId);
                List<CourseLevel> publishedLevels = allLevels.stream()
                        .filter(l -> l.getStatus() == CourseLevel.LevelStatus.PUBLISHED)
                        .toList();
                reconcilePublishedSequence(studentId, publishedLevels);
            });
        }
        return saved;
    }

    /**
     * Deletes a level, but only while nothing depends on it.
     *
     * <p>{@code course_levels} is the target of thirteen inbound foreign keys and almost
     * all of them are {@code NO ACTION}. The previous implementation deleted
     * {@code level_progress} and then called {@code delete(level)}, so any level that had
     * ever held content failed at the database and the instructor saw the raw MySQL
     * constraint name ("Cannot delete or update a parent row: a foreign key constraint
     * fails (`…`.`modules`, CONSTRAINT `FK…`)"), with no hint about what was in the way.</p>
     *
     * <p>Deleting those dependents instead would be destructive — assessments, quizzes,
     * bookings and the audit trail are a student's permanent record — so the delete is
     * pre-checked and refused with a named, counted 409 while writing nothing. The raw
     * driver message can therefore never reach a client.</p>
     *
     * <p>{@code level_progress} is the one dependent this operation legitimately owns:
     * it is derived progress state, and it is cleared as part of the successful delete.</p>
     */
    @Transactional
    public void deleteLevel(Long levelId) {
        CourseLevel level = getLevelById(levelId);
        assertLevelHasNoDependents(levelId);
        levelProgressRepository.deleteByLevel_LevelId(levelId);
        courseLevelRepository.delete(level);
    }

    /**
     * Reads every inbound {@code NO ACTION} foreign key of {@code course_levels} and refuses
     * the delete when any of them still points at the level. Each dependency is reported
     * with its real count so the instructor knows what to remove or archive; nothing is
     * written by this method.
     */
    private void assertLevelHasNoDependents(Long levelId) {
        List<String> dependents = new ArrayList<>();

        appendDependent(dependents, moduleRepository.countByLevel_LevelId(levelId), "module", "modules");
        appendDependent(dependents, quizRepository.countByLevel_LevelId(levelId), "quiz", "quizzes");
        appendDependent(dependents, quizAttemptRepository.countByLevel_LevelId(levelId),
                "quiz attempt", "quiz attempts");
        appendDependent(dependents, assessmentRepository.countByLevel_LevelId(levelId),
                "assessment", "assessments");
        appendDependent(dependents, studentBookingRepository.countByLevel_LevelId(levelId),
                "booking", "bookings");
        appendDependent(dependents, allocationEligibilityRepository.countByLevel_LevelId(levelId),
                "venue eligibility", "venue eligibilities");
        appendDependent(dependents, bookingSlotEligibilityRepository.countByLevel_LevelId(levelId),
                "slot eligibility", "slot eligibilities");
        appendDependent(dependents, studentLevelStatusHistoryRepository.countByLevel_LevelId(levelId),
                "status history entry", "status history entries");

        if (dependents.isEmpty()) {
            return;
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT,
                "This level still has " + joinWithAnd(dependents)
                        + ". Remove or archive them first.");
    }

    private static void appendDependent(List<String> target, long count, String singular, String plural) {
        if (count <= 0) {
            return;
        }
        target.add(count + " " + (count == 1 ? singular : plural));
    }

    /** "a", "a and b", "a, b and c" — readable in a toast without a wall of commas. */
    private static String joinWithAnd(List<String> parts) {
        if (parts.size() == 1) {
            return parts.get(0);
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.get(parts.size() - 1);
    }

    // ────────────────────────────────────────────────────────────────
    // Level Progress Management
    // ────────────────────────────────────────────────────────────────

    /**
     * Initialize level progress for a student when they enroll in a course.
     *
     * <p>The sequential unlock chain runs over PUBLISHED levels only. Draft and
     * archived levels are instructor workflow states that students cannot see or
     * complete, so they must never consume the "first level" slot or sit between
     * two published levels in the chain — doing so left the later published level
     * permanently LOCKED and its modules rendered with no lessons on the student
     * side. The first PUBLISHED level starts AVAILABLE, every other level starts
     * LOCKED, and existing rows are re-derived so content published (or added)
     * after enrollment becomes reachable.</p>
     */
    @Transactional
    public void initializeCourseProgress(Integer courseId, Integer studentId) {
        List<CourseLevel> levels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId);
        if (levels.isEmpty()) return;

        com.miniprojects.learnandassessportal.model.Course course = levels.get(0).getCourse();
        User student = userRepository.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));

        List<CourseLevel> publishedLevels = levels.stream()
                .filter(level -> level.getStatus() == CourseLevel.LevelStatus.PUBLISHED)
                .toList();
        Long frontierLevelId = publishedLevels.isEmpty() ? null : publishedLevels.get(0).getLevelId();

        for (CourseLevel level : levels) {
            if (!levelProgressRepository.existsByLevel_LevelIdAndStudent_UserId(level.getLevelId(), studentId)) {
                LevelProgress.LevelOverallStatus initialStatus =
                        frontierLevelId != null && frontierLevelId.equals(level.getLevelId())
                                ? LevelProgress.LevelOverallStatus.AVAILABLE
                                : LevelProgress.LevelOverallStatus.LOCKED;

                LevelProgress progress = LevelProgress.builder()
                        .level(level)
                        .student(student)
                        .course(course)
                        .learningStatus(LevelProgress.LearningStatus.NOT_STARTED)
                        .quizStatus(LevelProgress.QuizStatus.LOCKED)
                        .assessmentStatus(LevelProgress.AssessmentStatus.LOCKED)
                        .levelStatus(initialStatus)
                        .overallStatus(LevelProgress.OverallStatus.NOT_STARTED)
                        .build();
                levelProgressRepository.save(progress);
            }
        }

        reconcilePublishedSequence(studentId, publishedLevels);
        reconcileQuizUnlocks(studentId, publishedLevels);
    }

    /**
     * A level quiz published AFTER the student completed the learning content must
     * unlock the quiz on the next read. The learning reconcile only runs on lesson
     * toggles, so without this the dashboard and the my-courses summaries kept
     * reporting the quiz as LOCKED while the instructor's quiz was already published
     * — the student's "Start quiz" button stayed disabled.
     */
    private void reconcileQuizUnlocks(Integer studentId, List<CourseLevel> publishedLevels) {
        if (publishedLevels.isEmpty() || publishedLevels.get(0).getCourse() == null) return;
        Map<Long, LevelProgress> progressByLevel = levelProgressRepository
                .findByStudent_UserIdAndCourse_CourseIdOrderByLevel_LevelNumberAsc(
                        studentId, publishedLevels.get(0).getCourse().getCourseId())
                .stream()
                .filter(progress -> progress.getLevel() != null)
                .collect(Collectors.toMap(progress -> progress.getLevel().getLevelId(),
                        progress -> progress, (first, second) -> first));

        for (CourseLevel level : publishedLevels) {
            LevelProgress progress = progressByLevel.get(level.getLevelId());
            if (progress == null
                    || progress.getProgressStatus() == LevelProgress.ProgressStatus.BLOCKED
                    || progress.getLevelStatus() != LevelProgress.LevelOverallStatus.IN_PROGRESS
                    || progress.getLearningStatus() != LevelProgress.LearningStatus.COMPLETED
                    || progress.getQuizStatus() != LevelProgress.QuizStatus.LOCKED) {
                continue;
            }
            if (levelHasPublishedQuiz(level.getLevelId())) {
                progress.setQuizStatus(LevelProgress.QuizStatus.AVAILABLE);
                progress.setUpdatedAt(LocalDateTime.now());
                levelProgressRepository.save(progress);
                log.info("Unlocked quiz for student {} level {} (quiz published after learning completed)",
                        studentId, level.getLevelId());
            }
        }
    }

    /**
     * Re-derive the sequential unlock frontier over the published levels.
     *
     * <p>Walks the published levels in order and releases the first one that is
     * still LOCKED once every published level before it is done (a level counts as
     * done when it is COMPLETED or its canonical verdict is CLEARED). Nothing after
     * the frontier is touched, and only LOCKED rows are ever released — in-flight
     * (IN_PROGRESS / FAILED / REATTEMPT_REQUIRED) and settled (COMPLETED / BLOCKED)
     * levels are never reopened or downgraded by a read.</p>
     */
    private void reconcilePublishedSequence(Integer studentId, List<CourseLevel> publishedLevels) {
        for (CourseLevel level : publishedLevels) {
            LevelProgress progress = levelProgressRepository
                    .findByLevel_LevelIdAndStudent_UserId(level.getLevelId(), studentId)
                    .orElse(null);
            if (progress == null) {
                continue;
            }
            if (isPublishedLevelDone(progress)) {
                continue;
            }
            if (progress.getProgressStatus() != LevelProgress.ProgressStatus.BLOCKED
                    && progress.getLevelStatus() == LevelProgress.LevelOverallStatus.LOCKED) {
                progress.setLevelStatus(LevelProgress.LevelOverallStatus.AVAILABLE);
                progress.setUpdatedAt(LocalDateTime.now());
                levelProgressRepository.save(progress);
                log.info("Released level {} for student {} — every earlier published level is complete",
                        level.getLevelId(), studentId);
            }
            // The chain stops at the first unfinished published level.
            break;
        }
    }

    private boolean isPublishedLevelDone(LevelProgress progress) {
        return progress.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED
                || progress.getProgressStatus() == LevelProgress.ProgressStatus.CLEARED;
    }

    /**
     * Reconcile level progress for an already-enrolled student. This is safe to
     * call from student read paths and repairs data created before a level was
     * added to the course.
     * <p>This method ensures ALL levels have progress rows and the unlock
     * frontier is properly derived, even for levels published after enrollment.</p>
     */
    @Transactional
    public void ensureCourseProgress(Integer courseId, Integer studentId) {
        initializeCourseProgress(courseId, studentId);
        // After initializaCourseProgress, ensure the published sequence is
        // fully reconciled so that any newly-published levels get released.
        List<CourseLevel> allLevels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId);
        List<CourseLevel> publishedLevels = allLevels.stream()
                .filter(level -> level.getStatus() == CourseLevel.LevelStatus.PUBLISHED)
                .toList();
        if (!publishedLevels.isEmpty()) {
            reconcilePublishedSequence(studentId, publishedLevels);
        }
    }

    /**
     * Get all level progress for a student in a course, ordered by level number.
     */
    @Transactional(readOnly = true)
    public List<LevelProgress> getStudentCourseProgress(Integer studentId, Integer courseId) {
        return levelProgressRepository.findByStudent_UserIdAndCourse_CourseIdOrderByLevel_LevelNumberAsc(studentId, courseId);
    }

    /**
     * Get the current (highest available or in-progress) level for a student in a course.
     */
    @Transactional(readOnly = true)
    public Optional<LevelProgress> getCurrentLevelProgress(Integer studentId, Integer courseId) {
        List<LevelProgress> progressList = getStudentCourseProgress(studentId, courseId);
        return progressList.stream()
                .filter(p -> p.getLevelStatus() != LevelProgress.LevelOverallStatus.COMPLETED
                        && p.getLevelStatus() != LevelProgress.LevelOverallStatus.LOCKED)
                .findFirst();
    }

    /**
     * Get a student's progress for a specific level.
     */
    @Transactional(readOnly = true)
    public LevelProgress getStudentLevelProgress(Integer studentId, Long levelId) {
        return levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level progress not found"));
    }

    // ────────────────────────────────────────────────────────────────
    // Learning Progress
    // ────────────────────────────────────────────────────────────────

    /**
     * Mark learning as completed for a student in a specific level.
     * Validates: student is enrolled, level is accessible (not locked).
     */
    @Transactional
    public LevelProgress completeLearning(Integer studentId, Long levelId) {
        LevelProgress progress = getAccessibleProgress(studentId, levelId);
        progress.setLearningStatus(LevelProgress.LearningStatus.COMPLETED);
        progress.setUpdatedAt(LocalDateTime.now());

        // Update level status if it was just available
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.AVAILABLE
                || progress.getLevelStatus() == LevelProgress.LevelOverallStatus.IN_PROGRESS) {
            progress.setLevelStatus(LevelProgress.LevelOverallStatus.IN_PROGRESS);
            progress.setOverallStatus(LevelProgress.OverallStatus.IN_PROGRESS);
        }

        // Unlock quiz
        progress.setQuizStatus(LevelProgress.QuizStatus.AVAILABLE);
        return levelProgressRepository.save(progress);
    }

    /**
     * Check if learning is completed for a level.
     */
    @Transactional(readOnly = true)
    public boolean isLearningCompleted(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
        return progress != null && progress.getLearningStatus() == LevelProgress.LearningStatus.COMPLETED;
    }

    /**
     * True when the level (directly via Quiz.level, or via any module linked to
     * this level) has at least one published quiz. A level with no published quiz
     * has no quiz gate — passing/attempting a quiz is not required to reach the
     * assessment.
     */
    @Transactional(readOnly = true)
    public boolean levelHasPublishedQuiz(Long levelId) {
        boolean direct = quizRepository.findByLevel_LevelId(levelId).stream()
                .anyMatch(q -> Boolean.TRUE.equals(q.getPublished()));
        if (direct) return true;
        return getLevelModules(levelId).stream()
                .flatMap(mod -> quizRepository.findByModule_ModuleId(mod.getModuleId()).stream())
                .anyMatch(q -> Boolean.TRUE.equals(q.getPublished()));
    }

    /**
     * True when every lesson of every module linked to this level is marked
     * complete by the student. A level with no modules/lessons is considered
     * complete (vacuous truth).
     */
    @Transactional(readOnly = true)
    public boolean areAllLevelLessonsCompleted(Integer studentId, Long levelId) {
        for (Module mod : getLevelModules(levelId)) {
            if (mod.getLessons() == null || mod.getLessons().isEmpty()) continue;
            for (Lesson l : mod.getLessons()) {
                if (!lessonProgressRepository.existsByStudent_UserIdAndLesson_LessonId(studentId, l.getLessonId())) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Reconcile a level's learning phase from the actual lesson-completion state.
     * Called from {@link LessonProgressService#setCompleted} after every lesson
     * toggle: when all lessons of the level's linked module(s) are done, learning
     * becomes COMPLETED and the quiz unlocks (AVAILABLE); when lessons are
     * unmarked, learning reverts to NOT_STARTED and the unlocked quiz back to
     * LOCKED — but a PASSED quiz is never downgraded.
     *
     * @return the updated progress, or null when the student has no row for the level
     */
    @Transactional
    public LevelProgress reconcileLevelLearningProgress(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
        if (progress == null) return null;
        if (progress.getProgressStatus() == LevelProgress.ProgressStatus.BLOCKED) return progress;
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.LOCKED) return progress;
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED) return progress;
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.FAILED) return progress;

        boolean allLessonsDone = areAllLevelLessonsCompleted(studentId, levelId);
        boolean quizPassed = progress.getQuizStatus() == LevelProgress.QuizStatus.PASSED;

        if (allLessonsDone) {
            if (progress.getLearningStatus() != LevelProgress.LearningStatus.COMPLETED) {
                progress.setLearningStatus(LevelProgress.LearningStatus.COMPLETED);
                progress.setLevelStatus(LevelProgress.LevelOverallStatus.IN_PROGRESS);
                progress.setOverallStatus(LevelProgress.OverallStatus.IN_PROGRESS);
                progress.setUpdatedAt(LocalDateTime.now());
            }
            // Unlock the quiz when the level actually owns one and it is still gated.
            if (!quizPassed && progress.getQuizStatus() == LevelProgress.QuizStatus.LOCKED
                    && levelHasPublishedQuiz(levelId)) {
                progress.setQuizStatus(LevelProgress.QuizStatus.AVAILABLE);
                progress.setUpdatedAt(LocalDateTime.now());
            }
        } else if (!quizPassed
                && progress.getLearningStatus() == LevelProgress.LearningStatus.COMPLETED) {
            // Lessons unmarked before the quiz was passed → reopen learning.
            progress.setLearningStatus(LevelProgress.LearningStatus.NOT_STARTED);
            if (progress.getQuizStatus() == LevelProgress.QuizStatus.AVAILABLE
                    || progress.getQuizStatus() == LevelProgress.QuizStatus.IN_PROGRESS) {
                progress.setQuizStatus(LevelProgress.QuizStatus.LOCKED);
            }
            progress.setUpdatedAt(LocalDateTime.now());
        }

        return levelProgressRepository.save(progress);
    }

    // ────────────────────────────────────────────────────────────────
    // Quiz Progress
    // ────────────────────────────────────────────────────────────────

    /**
     * Server-authoritative quiz evaluation for level progression.
     * Instead of trusting the frontend percentage, we verify against actual quiz attempt records.
     *
     * @param studentId the student
     * @param levelId the level
     * @param quizId the quiz ID (to verify the attempt)
     * @param reportedPercentage the percentage claimed by the frontend
     * @return updated level progress
     */
    @Transactional
    public LevelProgress evaluateLevelQuiz(Integer studentId, Long levelId, Long quizId, Double reportedPercentage) {
        LevelProgress progress = getAccessibleProgress(studentId, levelId);
        CourseLevel level = progress.getLevel();
        double passPercent = level.getQuizPassPercent();

        // Don't downgrade a PASSED quiz — once passed, it stays passed
        if (progress.getQuizStatus() == LevelProgress.QuizStatus.PASSED) {
            return progress;
        }

        // SERVER-AUTHORITATIVE: the percentage always comes from the latest SCORED
        // quiz attempt for this student. The client-reported percentage is NEVER
        // trusted — it is only echoed back by the controller for display compat.
        // (In-progress attempts have submittedAt NULL and percentage 0 — excluded.)
        Long effectiveQuizId = quizId != null ? quizId : resolvePublishedLevelQuizId(level);
        if (effectiveQuizId == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No quiz is configured for this level");
        }
        List<QuizAttempt> attempts = quizAttemptRepository
                .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNotNullOrderByAttemptDateDesc(studentId, effectiveQuizId);
        if (attempts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Take the quiz first");
        }
        Double actualPercentage = attempts.get(0).getPercentage();
        if (actualPercentage == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quiz percentage could not be determined");
        }

        if (actualPercentage >= passPercent) {
            progress.setQuizStatus(LevelProgress.QuizStatus.PASSED);
            progress.setAssessmentStatus(LevelProgress.AssessmentStatus.ELIGIBLE);
        } else {
            progress.setQuizStatus(LevelProgress.QuizStatus.FAILED);
        }

        progress.setUpdatedAt(LocalDateTime.now());
        return levelProgressRepository.save(progress);
    }

    /**
     * Deterministic resolution of the level's published quiz, mirroring the
     * student quiz endpoint: a level-linked published quiz with the highest id
     * wins; otherwise the level's module published quiz (highest id). Returns
     * null when the level has no published quiz.
     */
    private Long resolvePublishedLevelQuizId(CourseLevel level) {
        List<Quiz> levelQuizzes = quizRepository.findByLevel_LevelId(level.getLevelId()).stream()
                .filter(q -> Boolean.TRUE.equals(q.getPublished()))
                .toList();
        if (!levelQuizzes.isEmpty()) {
            return levelQuizzes.stream().max(Comparator.comparing(Quiz::getQuizId)).map(Quiz::getQuizId).orElse(null);
        }
        return moduleRepository.findByLevel_LevelId(level.getLevelId()).stream()
                .flatMap(m -> quizRepository.findByModule_ModuleId(m.getModuleId()).stream())
                .filter(q -> Boolean.TRUE.equals(q.getPublished()))
                .max(Comparator.comparing(Quiz::getQuizId))
                .map(Quiz::getQuizId)
                .orElse(null);
    }

    /**
     * Check if quiz is passed for a level.
     */
    @Transactional(readOnly = true)
    public boolean isQuizPassed(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
        return progress != null && progress.getQuizStatus() == LevelProgress.QuizStatus.PASSED;
    }

    /**
     * Update quiz status (e.g., after attempt exhaustion).
     */
    @Transactional
    public LevelProgress updateQuizStatus(Integer studentId, Long levelId, LevelProgress.QuizStatus status) {
        LevelProgress progress = getAccessibleProgress(studentId, levelId);
        progress.setQuizStatus(status);
        progress.setUpdatedAt(LocalDateTime.now());
        return levelProgressRepository.save(progress);
    }

    // ────────────────────────────────────────────────────────────────
    // Assessment Progress
    // ────────────────────────────────────────────────────────────────

    /**
     * Validate assessment eligibility server-side.
     * Returns true only if learning is completed AND quiz is passed (or the level
     * has no published quiz) AND assessment status allows booking.
     */
    @Transactional(readOnly = true)
    public boolean isAssessmentEligible(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
        if (progress == null) return false;
        if (progress.getProgressStatus() == LevelProgress.ProgressStatus.BLOCKED) return false;
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.LOCKED) return false;
        boolean hasQuiz = levelHasPublishedQuiz(levelId);
        boolean levelStatusOk = progress.getLearningStatus() == LevelProgress.LearningStatus.COMPLETED
                && (!hasQuiz || progress.getQuizStatus() == LevelProgress.QuizStatus.PASSED)
                && (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.ELIGIBLE
                    || progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.BOOKING_REQUIRED);
        if (!levelStatusOk) {
            return false;
        }
        if (!areAllLevelLessonsCompleted(studentId, levelId)) {
            return false;
        }
        // Cooldown after a failed/unattended assessment (admin-configured notice
        // period on the IST clock — same source as the student panel display).
        if (isAssessmentCooldownActive(studentId, levelId)) {
            return false;
        }
        return true;
    }

    /** Rebooking cooldown duration after an assessment slot starts. */
    public static final int REBOOKING_COOLDOWN_HOURS = 12;

    /**
     * Resolve the assessment slot's start time for an {@link AssessmentResult},
     * falling back to attempt start / deadline / completion time only when the
     * slot-start snapshot is absent.
     */
    public LocalDateTime resolveSlotStartReference(AssessmentResult result) {
        if (result == null) {
            return null;
        }
        if (result.getAttempt() != null) {
            if (result.getAttempt().getSlotStartAt() != null) {
                return result.getAttempt().getSlotStartAt();
            }
            if (result.getAttempt().getBooking() != null
                    && result.getAttempt().getBooking().getSlot() != null
                    && result.getAttempt().getBooking().getSlot().getStartDateTime() != null) {
                return result.getAttempt().getBooking().getSlot().getStartDateTime();
            }
            if (result.getAttempt().getStartedAt() != null) {
                return result.getAttempt().getStartedAt();
            }
            if (result.getAttempt().getDeadlineAt() != null) {
                return result.getAttempt().getDeadlineAt();
            }
        }
        return result.getCompletedAt();
    }

    /**
     * The single authoritative booking-cooldown window for a level's assessment.
     *
     * <p>Both the booking gate ({@link #isAssessmentCooldownActive}) and the student
     * panel payload ({@code StudentLevelController.getLevelAssessment}) read this one
     * resolver, so the decision to block booking and the countdown the student sees can
     * never come from two different computations.</p>
     *
     * @param active whether a cooldown currently blocks rebooking
     * @param endsAt the instant booking reopens (IST)
     * @param referenceTime the event the clock runs from (slot start time)
     * @param reason {@code FAILED} or {@code NOT_ATTENDED}
     */
    public record CooldownWindow(boolean active, LocalDateTime endsAt, LocalDateTime referenceTime, String reason) {
        public static CooldownWindow inactive() {
            return new CooldownWindow(false, null, null, null);
        }
    }

    /**
     * Resolve the 12-hour rebooking cooldown after a failed or unattended assessment,
     * measured from the assessment slot's actual start time in Asia/Kolkata:
     * <ol>
     *   <li><b>FAILED</b> — the latest result carries an explicit non-pass decision
     *       (NOT_CLEARED / BLOCKED), or is a published auto-graded fail. A MANUAL result
     *       still awaiting the instructor verdict (PENDING, unpublished) is NOT a failure
     *       and never starts the clock.</li>
     *   <li><b>NOT_ATTENDED</b> — the student's latest booking was swept to EXPIRED (the
     *       slot ended without the booking closing out) AND they were never marked
     *       PRESENT AND they never started an attempt on it, AND they have not passed.</li>
     * </ol>
     */
    @Transactional(readOnly = true)
    public CooldownWindow resolveAssessmentCooldown(Integer studentId, Long levelId) {
        if (levelId == null || studentId == null) return CooldownWindow.inactive();
        Assessment assessment = assessmentRepository.findFirstByLevel_LevelIdOrderByCreatedAtDescAssessmentIdDesc(levelId).orElse(null);
        if (assessment == null) return CooldownWindow.inactive();

        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        int cooldownHours = REBOOKING_COOLDOWN_HOURS;
        double passMarks = assessment.getPassMarks() != null ? assessment.getPassMarks() : 50.0;

        Optional<AssessmentResult> latestResultOpt = assessmentResultRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessment.getAssessmentId(), studentId);

        // 1. FAILED — explicit non-pass, or a published auto-graded fail. An unpublished
        //    PENDING (Manual Correction awaiting a verdict) is deliberately excluded.
        if (latestResultOpt.isPresent()) {
            AssessmentResult result = latestResultOpt.get();
            AssessmentResult.FinalStatus finalStatus = result.getFinalStatus();
            boolean isFailed = finalStatus == AssessmentResult.FinalStatus.NOT_CLEARED
                    || finalStatus == AssessmentResult.FinalStatus.BLOCKED
                    || (finalStatus == AssessmentResult.FinalStatus.PENDING
                        && Boolean.TRUE.equals(result.getPublished())
                        && result.getPercentage() < passMarks);

            if (isFailed) {
                LocalDateTime reference = resolveSlotStartReference(result);
                if (reference == null) {
                    reference = now;
                }
                LocalDateTime end = reference.plusHours(cooldownHours);
                if (now.isBefore(end)) {
                    return new CooldownWindow(true, end, reference, "FAILED");
                }
            }
        }

        // 2. NOT_ATTENDED — only a genuine no-show: an EXPIRED booking the student
        //    neither attended (no PRESENT row, no started attempt) nor passed on.
        //    Also covers the window where slot has ended without attendance even before
        //    the sweep marks the booking EXPIRED.
        var latestBookingOpt = studentBookingRepository
                .findTopByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(studentId, assessment.getAssessmentId());
        if (latestBookingOpt.isPresent()) {
            StudentBooking booking = latestBookingOpt.get();
            boolean isSlotEnded = booking.getSlot() != null && booking.getSlot().getEndDateTime() != null
                    && now.isAfter(booking.getSlot().getEndDateTime());
            // A CANCELLED or COMPLETED booking is never an unattended no-show. CANCELLED is a staff-initiated
            // release (or cancellation), while COMPLETED is handled by the result check above.
            // Only EXPIRED, or active bookings whose slot has elapsed without attendance, may trigger NOT_ATTENDED.
            boolean isExpiredOrEnded = booking.getStatus() == StudentBooking.BookingStatus.EXPIRED
                    || (booking.getStatus() != StudentBooking.BookingStatus.CANCELLED
                        && booking.getStatus() != StudentBooking.BookingStatus.COMPLETED
                        && isSlotEnded);

            if (isExpiredOrEnded) {
                boolean hasPassed = latestResultOpt.isPresent()
                        && (latestResultOpt.get().getFinalStatus() == AssessmentResult.FinalStatus.CLEARED
                            || latestResultOpt.get().getPercentage() >= passMarks);

                if (!hasPassed && !hasAttendedBooking(booking)) {
                    LocalDateTime reference = booking.getSlot() != null && booking.getSlot().getStartDateTime() != null
                            ? booking.getSlot().getStartDateTime()
                            : booking.getUpdatedAt();
                    if (reference != null) {
                        LocalDateTime end = reference.plusHours(cooldownHours);
                        if (now.isBefore(end)) {
                            return new CooldownWindow(true, end, reference, "NOT_ATTENDED");
                        }
                    }
                }
            }
        }

        return CooldownWindow.inactive();
    }

    /**
     * Whether the student actually attended the slot this booking reserved: a PRESENT
     * attendance row (the instructor roll-call's authoritative mark) OR an attempt on
     * this booking that got past CREATED (they entered the exam even if attendance was
     * never marked, or was later flipped ABSENT).
     */
    private boolean hasAttendedBooking(StudentBooking booking) {
        if (booking == null || booking.getBookingId() == null) return false;
        if (assessmentAttendanceRepository.findByBooking_BookingId(booking.getBookingId())
                .map(a -> a.getStatus() == AssessmentAttendance.Status.PRESENT)
                .orElse(false)) {
            return true;
        }
        return assessmentAttemptRepository.countByBooking_BookingIdAndStatusIn(
                booking.getBookingId(), ATTENDED_ATTEMPT_STATUSES) > 0;
    }

    /**
     * Check if a student is in the booking cooldown period after failing an assessment
     * or missing their booked slot. Delegates to {@link #resolveAssessmentCooldown} —
     * the one resolver shared with the student panel.
     */
    @Transactional(readOnly = true)
    public boolean isAssessmentCooldownActive(Integer studentId, Long levelId) {
        return resolveAssessmentCooldown(studentId, levelId).active();
    }

    /**
     * The per-cycle attempt cap actually in force for a level: the configured
     * {@code course_levels.attempt_limit} when set (and sane), else the business
     * default of {@value #DEFAULT_ATTEMPT_LIMIT}. Booking, the fail-time reset, the
     * no-show reset and the student payload all read this one value so the cap can
     * never be enforced as one number and displayed as another.
     */
    public int effectiveAttemptLimit(CourseLevel level) {
        if (level == null) return DEFAULT_ATTEMPT_LIMIT;
        Integer configured = level.getAttemptLimit();
        return (configured != null && configured >= 1) ? configured : DEFAULT_ATTEMPT_LIMIT;
    }

    /**
     * Mark assessment as booked for a student.
     */
    @Transactional
    public LevelProgress bookAssessment(Integer studentId, Long levelId) {
        LevelProgress progress = getAccessibleProgress(studentId, levelId);
        if (progress.getAssessmentStatus() != LevelProgress.AssessmentStatus.ELIGIBLE
                && progress.getAssessmentStatus() != LevelProgress.AssessmentStatus.BOOKING_REQUIRED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not eligible to book this assessment");
        }
        progress.setAssessmentStatus(LevelProgress.AssessmentStatus.BOOKED);
        progress.setUpdatedAt(LocalDateTime.now());
        return levelProgressRepository.save(progress);
    }

    /**
     * Suspend a level's assessment at SUBMITTED for the Manual Correction workflow.
     *
     * <p>Called from {@code finishAssessment} when {@code resultVisibility == MANUAL}:
     * the level is deliberately NOT auto-graded (no PASSED/FAILED, no
     * CLEARED/NOT_CLEARED decision, no unlock). Keeping it at SUBMITTED closes the
     * booking gate and the student sees "Result Pending" until the instructor issues
     * a CLEARED / NOT_CLEARED / BLOCKED verdict via {@code submitResultVerdict}.</p>
     */
    @Transactional
    public LevelProgress suspendAssessmentAtSubmission(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level progress not found"));
        progress.setAssessmentStatus(LevelProgress.AssessmentStatus.SUBMITTED);
        progress.setUpdatedAt(LocalDateTime.now());
        return levelProgressRepository.save(progress);
    }

    /**
     * Evaluate assessment result for level progression.
     * If PASS: level is completed, next level is unlocked.
     * If FAIL: reattempt policy is per-cycle — course_levels.attempt_limit is the
     * per-cycle cap. Remaining attempts in the cycle → auto-eligible re-book; at the
     * per-cycle cap the level's LEARNING + QUIZ are auto-reset for a fresh cycle.
     */
    @Transactional
    public LevelProgress evaluateLevelAssessment(Integer studentId, Long levelId, boolean passed) {
        LevelProgress progress = getAccessibleProgress(studentId, levelId);

        if (passed) {
            progress.setAssessmentStatus(LevelProgress.AssessmentStatus.PASSED);
            progress.setLevelStatus(LevelProgress.LevelOverallStatus.COMPLETED);
            progress.setOverallStatus(LevelProgress.OverallStatus.COMPLETED);
            progress.setCompletedAt(LocalDateTime.now());
            progress.setUpdatedAt(LocalDateTime.now());
            levelProgressRepository.save(progress);

            // Check if this was the final level — if so, mark course enrollment as completed.
            // "Final" is measured against PUBLISHED levels: a trailing DRAFT level is not
            // student content yet and must not keep the enrollment open forever.
            CourseLevel completedLevel = progress.getLevel();
            boolean higherPublishedLevelExists = courseLevelRepository
                    .findByCourse_CourseIdOrderByLevelNumberAsc(completedLevel.getCourse().getCourseId()).stream()
                    .anyMatch(candidate -> candidate.getLevelNumber() != null
                            && candidate.getLevelNumber() > completedLevel.getLevelNumber()
                            && candidate.getStatus() == CourseLevel.LevelStatus.PUBLISHED);
            if (!higherPublishedLevelExists) {
                // This is the final level — mark enrollment as completed
                courseEnrollmentRepository.findByCourse_CourseIdAndStudent_UserId(
                        completedLevel.getCourse().getCourseId(), studentId
                ).ifPresent(enrollment -> {
                    if (!Boolean.TRUE.equals(enrollment.getCompleted())) {
                        enrollment.setCompleted(true);
                        enrollment.setCompletedAt(LocalDateTime.now());
                        courseEnrollmentRepository.save(enrollment);
                        log.info("Course {} completed for student {} (final level {})",
                                completedLevel.getCourse().getCourseId(), studentId, levelId);
                    }
                });
            }

            unlockNextLevel(studentId, levelId);
        } else {
            CourseLevel level = progress.getLevel();

            // A failure must never reopen a settled level. Two sources can deliver a
            // late failure for an already-decided level: a duplicated finalization of an
            // older attempt, and a result re-graded after the fact. Reopening would
            // silently move a COMPLETED level back to IN_PROGRESS (losing its place in
            // the course) or clear the completion timestamp, and a BLOCKED level must
            // only ever be released by an instructor/admin decision. The authoritative
            // progressStatus decision is left to StudentProgressionService.
            if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED
                    || progress.getProgressStatus() == LevelProgress.ProgressStatus.CLEARED
                    || progress.getProgressStatus() == LevelProgress.ProgressStatus.BLOCKED) {
                log.info("Ignoring failed assessment for student {} level {} — level is already settled (levelStatus={}, progressStatus={})",
                        studentId, levelId, progress.getLevelStatus(), progress.getProgressStatus());
                return progress;
            }

            // Reattempt policy (V062): level.attemptLimit (or the business default of
            // DEFAULT_ATTEMPT_LIMIT when unset) is the per-cycle cap. Counters are
            // incremented at booking time (registerAssessmentAttempt), so at fail time
            // currentCycleAttemptCount already includes this failed attempt.
            int used = progress.getCurrentCycleAttemptCount() == null
                    ? 0 : progress.getCurrentCycleAttemptCount();
            int cycleLimit = effectiveAttemptLimit(level);
            boolean exhausted = used >= cycleLimit;

            if (exhausted) {
                // Per-cycle cap reached — reset the level's learning + quiz so the student
                // can redo the CURRENT level in a fresh cycle (cycle++). All attempts,
                // results, submissions, proctoring and audit history are preserved.
                progress = resetLevelForRedo(studentId, levelId,
                        "Per-cycle attempt cap reached (cycle " + progress.getCurrentAttemptCycle()
                                + ", " + used + "/" + cycleLimit + ")");
                log.info("Student {} reached per-cycle attempt cap for level {} — learning+quiz reset for cycle {}",
                        studentId, levelId, progress.getCurrentAttemptCycle());
            } else {
                // Remaining attempts in the cycle — auto-eligible for another booking.
                // No instructor-approval step exists.
                progress.setAssessmentStatus(LevelProgress.AssessmentStatus.ELIGIBLE);
                progress.setLevelStatus(LevelProgress.LevelOverallStatus.IN_PROGRESS);
                progress.setUpdatedAt(LocalDateTime.now());
                progress = levelProgressRepository.save(progress);
                log.info("Student {} failed assessment for level {} — auto-eligible for reattempt (cycle {}, {}/{} used)",
                        studentId, levelId,
                        progress.getCurrentAttemptCycle() == null ? 1 : progress.getCurrentAttemptCycle(),
                        used, cycleLimit);
            }
        }

        return progress;
    }

    /**
     * Reconcile a stale BOOKED assessment status.
     *
     * <p>The level-progress assessmentStatus is set to BOOKED when a student books a slot
     * (bookAssessment), but it is never rolled back when that booking is deleted,
     * cancelled, or expired. Since booking gate logic relies on the persisted status
     * (isAssessmentEligible checks for ELIGIBLE/BOOKING_REQUIRED), a stale BOOKED value
     * leaves the student permanently stuck on the "Assessment Booked" screen with no
     * way to re-book.</p>
     *
     * <p>This method verifies the persisted status against the actual active bookings for
     * the level's assessment. If the status is BOOKED but no active booking exists,
     * it resets the status to ELIGIBLE so the student can book again. It is safe to call
     * on every level-assessment read (the write only happens when the data is stale).</p>
     *
     * <p>Only a stale BOOKED value is ever downgraded. A settled outcome — PASSED,
     * FAILED, TERMINATED — is a decision about a completed attempt, and a level that is
     * already COMPLETED or BLOCKED must not be reopened by a booking read.</p>
     *
     * @return the (possibly updated) LevelProgress
     */
    @Transactional
    public LevelProgress reconcileBookedAssessmentStatus(Integer studentId, Long levelId) {
        // A reconcile is a best-effort consistency pass driven by booking lifecycle
        // events, so a student with no progress row for this level simply has nothing
        // to reconcile. Returning null (instead of throwing 404) is what lets the
        // caller treat the roll-back as genuinely optional — throwing here would mark
        // the caller's shared transaction rollback-only and surface a 500 for an
        // operation that in fact succeeded.
        LevelProgress progress = levelProgressRepository
                .findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElse(null);
        if (progress == null) {
            return null;
        }
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED
                || progress.getProgressStatus() == LevelProgress.ProgressStatus.BLOCKED) {
            return progress;
        }

        // A MANUAL-correction result awaiting its verdict owns the reset decision
        // (evaluateLevelAssessment applies it when the verdict lands). Reconciling now
        // would race a second, premature learning restart — never touch the level while
        // one is in flight.
        if (hasUnsettledVerdict(studentId, levelId)) {
            return progress;
        }

        // A level can hold multiple assessments, and a student's active booking may be on a
        // sibling assessment. Check the level as a whole rather than the single
        // findFirstByLevel... assessment so a real booking is never treated as stale.
        boolean hasAnyActiveBooking = !studentBookingRepository
                .findActiveBookingsForLevel(studentId, levelId, List.of(
                        StudentBooking.BookingStatus.BOOKED,
                        StudentBooking.BookingStatus.CONFIRMED,
                        StudentBooking.BookingStatus.CHECKED_IN,
                        StudentBooking.BookingStatus.IN_PROGRESS))
                .isEmpty();
        if (hasAnyActiveBooking) {
            return progress;
        }

        int used = progress.getCurrentCycleAttemptCount() == null
                ? 0 : progress.getCurrentCycleAttemptCount();
        int cycleLimit = effectiveAttemptLimit(progress.getLevel());

        if (used >= cycleLimit) {
            // The cycle was exhausted without a graded fail-evaluation ever running —
            // bookings swept to EXPIRED by a no-show, a staff-cancelled seat, or a
            // TERMINATED attempt that never produced a result. Without this the student
            // would sit bookable-looking-but-refused forever, because
            // canBookAssessmentAttempt refuses once the cap is spent and nothing else
            // fires resetLevelForRedo. Applies the same learning restart the graded-fail
            // path uses — history is preserved, cycle++, counters reset. Runs from ANY
            // non-settled status (a stranded student is normally ELIGIBLE, not BOOKED —
            // the old BOOKED-only gate is what left them stuck).
            progress = resetLevelForRedo(studentId, levelId,
                    "Per-cycle attempt cap reached without a graded attempt (cycle "
                            + (progress.getCurrentAttemptCycle() == null ? 1 : progress.getCurrentAttemptCycle())
                            + ", " + used + "/" + cycleLimit + ")");
            log.info("Student {} exhausted cycle {} for level {} without a graded attempt — learning+quiz reset on reconcile",
                    studentId,
                    progress.getCurrentAttemptCycle() == null ? 1 : progress.getCurrentAttemptCycle(),
                    levelId);
        } else if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.BOOKED) {
            // Only a stale BOOKED is ever downgraded to ELIGIBLE. A settled outcome —
            // PASSED, FAILED, TERMINATED — is a decision about a completed attempt, and a
            // level that is already COMPLETED or BLOCKED must not be reopened by a
            // booking read (guarded above).
            progress.setAssessmentStatus(LevelProgress.AssessmentStatus.ELIGIBLE);
            progress.setUpdatedAt(LocalDateTime.now());
            progress = levelProgressRepository.save(progress);
            log.info("Reconciled stale BOOKED -> ELIGIBLE for student {} level {} (no active booking)",
                    studentId, levelId);
        }
        return progress;
    }

    /**
     * True when the student has a result still awaiting its MANUAL-correction verdict
     * on any assessment of this level. Used to keep the exhausted-cycle reset from
     * racing the verdict path, which owns resetLevelForRedo when a verdict lands.
     */
    private boolean hasUnsettledVerdict(Integer studentId, Long levelId) {
        if (levelId == null) {
            return false;
        }
        return assessmentResultRepository.existsByAssessment_Level_LevelIdAndStudent_UserIdAndFinalStatus(
                levelId, studentId, AssessmentResult.FinalStatus.PENDING);
    }

    /**
     * Self-heal for a student stranded at the per-cycle cap: the cycle is spent but no
     * graded fail ever ran (no-shows, staff cancels, TERMINATED attempts without a
     * result), so nothing would ever call resetLevelForRedo and
     * {@link #canBookAssessmentAttempt} refuses every booking forever.
     *
     * <p>Called by the booking gate when the cap check refuses. Applies the same
     * learning restart the graded-fail path uses (history preserved, cycle++, counters
     * reset) and reports whether a reset happened, so the caller can answer with the
     * truthful "complete the learning and quiz" message instead of the dead-end
     * "reattempts reopen after the cycle resets". Never touches a settled level, an
     * active booking, or a level whose MANUAL verdict is still pending.</p>
     *
     * @return true when a reset was applied (the student must now redo learning+quiz)
     */
    @Transactional
    public boolean reopenExhaustedCycleIfStuck(Integer studentId, Long levelId) {
        if (levelId == null) {
            return false;
        }
        LevelProgress progress = levelProgressRepository
                .findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
        if (progress == null) {
            return false;
        }
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED
                || progress.getProgressStatus() == LevelProgress.ProgressStatus.CLEARED
                || progress.getProgressStatus() == LevelProgress.ProgressStatus.BLOCKED) {
            return false;
        }
        int used = progress.getCurrentCycleAttemptCount() == null
                ? 0 : progress.getCurrentCycleAttemptCount();
        if (used < effectiveAttemptLimit(progress.getLevel())) {
            return false;
        }
        boolean hasActiveBooking = !studentBookingRepository
                .findActiveBookingsForLevel(studentId, levelId, List.of(
                        StudentBooking.BookingStatus.BOOKED,
                        StudentBooking.BookingStatus.CONFIRMED,
                        StudentBooking.BookingStatus.CHECKED_IN,
                        StudentBooking.BookingStatus.IN_PROGRESS))
                .isEmpty();
        if (hasActiveBooking || hasUnsettledVerdict(studentId, levelId)) {
            return false;
        }
        resetLevelForRedo(studentId, levelId,
                "Per-cycle attempt cap reached without a graded attempt — reopened at booking gate (cycle "
                        + (progress.getCurrentAttemptCycle() == null ? 1 : progress.getCurrentAttemptCycle())
                        + ", " + used + "/" + effectiveAttemptLimit(progress.getLevel()) + ")");
        log.info("Student {} exhausted cycle {} for level {} — learning+quiz reset at booking gate",
                studentId, levelId, progress.getCurrentAttemptCycle());
        return true;
    }

    // ────────────────────────────────────────────────────────────────
    // Per-Cycle Attempt Management (V062)
    // ────────────────────────────────────────────────────────────────

    /**
     * Register one assessment attempt against the student's per-cycle counters.
     *
     * <p>Called at ATTEMPT-CREATION time (the booking flow, and the lazy claim at
     * exam start) so the counters always include the attempt that is about to
     * happen. The returned cycle is persisted on the
     * {@code assessment_attempts.attempt_cycle} column.</p>
     *
     * <p>Level-less assessments ({@code level == null}) and students without a
     * level-progress row are not tracked — the counters only make sense inside the
     * level-wise progression model.</p>
     *
     * @return the current attempt cycle (cycle 1 unless a reset bumped it)
     */
    @Transactional
    public int getCurrentAttemptCycle(Integer studentId, Long levelId) {
        if (studentId == null || levelId == null) {
            return 1;
        }
        return levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .map(LevelProgress::getCurrentAttemptCycle)
                .filter(Objects::nonNull)
                .orElse(1);
    }

    public int registerAssessmentAttempt(Integer studentId, Long levelId) {
        if (levelId == null) {
            return 1;
        }
        LevelProgress progress = levelProgressRepository
                .findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
        if (progress == null) {
            courseLevelRepository.findById(levelId).ifPresent(lvl -> {
                if (lvl.getCourse() != null) {
                    ensureCourseProgress(studentId, lvl.getCourse().getCourseId());
                }
            });
            progress = levelProgressRepository
                    .findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
            if (progress == null) {
                return 1;
            }
        }
        int cycle = progress.getCurrentAttemptCycle() == null ? 1 : progress.getCurrentAttemptCycle();
        int cycleUsed = progress.getCurrentCycleAttemptCount() == null ? 0 : progress.getCurrentCycleAttemptCount();
        int totalUsed = progress.getTotalAttemptCount() == null ? 0 : progress.getTotalAttemptCount();
        progress.setCurrentCycleAttemptCount(cycleUsed + 1);
        progress.setTotalAttemptCount(totalUsed + 1);
        progress.setUpdatedAt(LocalDateTime.now());
        levelProgressRepository.save(progress);
        return cycle;
    }

    /**
     * Undo one registered attempt seat (V062 counters) when a staff cancel/remove
     * disposes of the booking that consumed it BEFORE the exam produced any work.
     *
     * <p>Mirror of {@link #registerAssessmentAttempt}: decrements
     * {@code currentCycleAttemptCount} and {@code totalAttemptCount} (clamped at 0).
     * The refund is scoped to the attempt's own cycle — if the level has since reset
     * into a newer cycle, that reset already zeroed the counters and the old cycle's
     * seat must not be subtracted from the new one, so nothing is touched. A missing
     * progress row and level-less assessments are likewise no-ops (nothing was ever
     * registered). Never touches learning/quiz/results/history — this is a pure
     * counter correction for a pristine, never-started placeholder attempt.</p>
     *
     * @param attemptCycle the cycle stamped on the attempt being refunded
     * @return true when a counter was actually decremented
     */
    @Transactional
    public boolean refundAssessmentAttempt(Integer studentId, Long levelId, Integer attemptCycle) {
        if (levelId == null) {
            return false;
        }
        LevelProgress progress = levelProgressRepository
                .findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
        if (progress == null) {
            return false;
        }
        int currentCycle = progress.getCurrentAttemptCycle() == null ? 1 : progress.getCurrentAttemptCycle();
        if (attemptCycle == null || attemptCycle != currentCycle) {
            return false;
        }
        int cycleUsed = progress.getCurrentCycleAttemptCount() == null ? 0 : progress.getCurrentCycleAttemptCount();
        int totalUsed = progress.getTotalAttemptCount() == null ? 0 : progress.getTotalAttemptCount();
        if (cycleUsed <= 0) {
            return false;
        }
        progress.setCurrentCycleAttemptCount(cycleUsed - 1);
        progress.setTotalAttemptCount(Math.max(0, totalUsed - 1));
        progress.setUpdatedAt(LocalDateTime.now());
        levelProgressRepository.save(progress);
        return true;
    }

    /**
     * Per-cycle booking gate used as a backstop at booking time: the student may
     * book another attempt in the CURRENT cycle only while the per-cycle cap is not
     * reached. The cap is {@link #effectiveAttemptLimit} — the configured
     * {@code course_levels.attemptLimit} when set, else the business default of
     * {@value #DEFAULT_ATTEMPT_LIMIT}. A missing progress row and level-less
     * assessments always allow booking (no counters exist for them).
     */
    @Transactional(readOnly = true)
    public boolean canBookAssessmentAttempt(Integer studentId, Long levelId) {
        if (levelId == null) {
            return true;
        }
        LevelProgress progress = levelProgressRepository
                .findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
        if (progress == null) {
            return true;
        }
        int cycleUsed = progress.getCurrentCycleAttemptCount() == null ? 0 : progress.getCurrentCycleAttemptCount();
        return cycleUsed < effectiveAttemptLimit(progress.getLevel());
    }

    /**
     * Reset a level's LEARNING (lessons) + QUIZ for a fresh attempt cycle after the
     * per-cycle assessment attempt cap is reached.
     *
     * <p>Effect: learningStatus NOT_STARTED, quizStatus LOCKED, assessmentStatus
     * LOCKED, levelStatus IN_PROGRESS (never LOCKED — that would break
     * getAccessibleProgress), overallStatus IN_PROGRESS, currentAttemptCycle++,
     * currentCycleAttemptCount = 0, completedAt cleared. Lesson-completion rows for
     * the level's lessons are deleted; quiz attempt HISTORY is preserved (only the
     * quiz gate re-opens when the student completes learning again). A SYSTEM audit
     * row is written so the reset is always traceable.</p>
     *
     * <p>Uses a DIRECT repository lookup (never getAccessibleProgress) so it may run
     * for a progress row in any state.</p>
     */
    @Transactional
    public LevelProgress resetLevelForRedo(Integer studentId, Long levelId, String reason) {
        LevelProgress progress = levelProgressRepository
                .findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level progress not found"));

        LevelProgress.ProgressStatus previousStatus = progress.getProgressStatus();
        CourseLevel level = progress.getLevel();

        lessonProgressRepository.deleteByStudent_UserIdAndLesson_Module_Level_LevelId(studentId, levelId);

        progress.setLearningStatus(LevelProgress.LearningStatus.NOT_STARTED);
        progress.setQuizStatus(LevelProgress.QuizStatus.LOCKED);
        progress.setAssessmentStatus(LevelProgress.AssessmentStatus.LOCKED);
        progress.setLevelStatus(LevelProgress.LevelOverallStatus.IN_PROGRESS);
        progress.setOverallStatus(LevelProgress.OverallStatus.IN_PROGRESS);
        progress.setCurrentAttemptCycle(
                (progress.getCurrentAttemptCycle() == null ? 1 : progress.getCurrentAttemptCycle()) + 1);
        progress.setCurrentCycleAttemptCount(0);
        progress.setCompletedAt(null);
        progress.setUpdatedAt(LocalDateTime.now());
        progress = levelProgressRepository.save(progress);

        User student = userRepository.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        StudentLevelStatusHistory history = StudentLevelStatusHistory.builder()
                .student(student)
                .course(level.getCourse())
                .level(level)
                .previousStatus(previousStatus)
                .newStatus(progress.getProgressStatus())
                .changeSource(StudentLevelStatusHistory.ChangeSource.SYSTEM)
                .reason(reason)
                .build();
        studentLevelStatusHistoryRepository.save(history);

        log.info("Reset level {} for student {} to cycle {} (learning+quiz): {}",
                levelId, studentId, progress.getCurrentAttemptCycle(), reason);
        return progress;
    }

    // ────────────────────────────────────────────────────────────────
    // Level Dashboard removed — functionality consolidated into
    // getCourseDashboard + CourseOverviewPage/CoursePlayerPage
    // ────────────────────────────────────────────────────────────────


    @Transactional
    public Map<String, Object> getCourseDashboard(Integer studentId, Integer courseId) {
        com.miniprojects.learnandassessportal.model.Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));

        ensureCourseProgress(courseId, studentId);
        List<CourseLevel> levels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId).stream()
                .filter(level -> level.getStatus() == CourseLevel.LevelStatus.PUBLISHED)
                .toList();
        List<LevelProgress> progressList = levelProgressRepository.findByStudent_UserIdAndCourse_CourseIdOrderByLevel_LevelNumberAsc(studentId, courseId);

        Map<Long, LevelProgress> progressMap = progressList.stream()
                .collect(Collectors.toMap(p -> p.getLevel().getLevelId(), p -> p));

        long completedCount = progressList.stream()
                .filter(p -> p.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED)
                .count();
        int totalLevels = levels.size();
        int progressPercent = totalLevels > 0 ? (int) Math.round((double) completedCount / totalLevels * 100) : 0;

        List<Map<String, Object>> levelsInfo = new ArrayList<>();
        for (CourseLevel level : levels) {
            LevelProgress progress = progressMap.get(level.getLevelId());
            if (progress != null && progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.BOOKED) {
                LevelProgress reconciled = reconcileBookedAssessmentStatus(studentId, level.getLevelId());
                if (reconciled != null) {
                    progress = reconciled;
                }
            }
            Map<String, Object> levelInfo = new LinkedHashMap<>();
            levelInfo.put("levelId", level.getLevelId());
            levelInfo.put("levelNumber", level.getLevelNumber());
            levelInfo.put("title", level.getTitle());
            levelInfo.put("description", level.getDescription());
            levelInfo.put("concepts", level.getConcepts());
            levelInfo.put("hasQuiz", levelHasPublishedQuiz(level.getLevelId()));

            if (progress != null) {
                int actualAttempts = (int) assessmentAttemptRepository.countByLevelAndStudentAndStatusNotIn(
                        level.getLevelId(), studentId, UNSTARTED_ATTEMPT_STATUSES);
                if (progress.getTotalAttemptCount() == null || actualAttempts > progress.getTotalAttemptCount()) {
                    progress.setTotalAttemptCount(actualAttempts);
                    levelProgressRepository.save(progress);
                }
                levelInfo.put("levelStatus", progress.getLevelStatus().name());
                levelInfo.put("learningStatus", progress.getLearningStatus().name());
                levelInfo.put("quizStatus", progress.getQuizStatus().name());
                levelInfo.put("assessmentStatus", progress.getAssessmentStatus().name());
                levelInfo.put("nextAction", determineNextAction(progress));
                levelInfo.put("completedAt", progress.getCompletedAt());
                levelInfo.put("totalAttemptCount", progress.getTotalAttemptCount() != null ? progress.getTotalAttemptCount() : 0);
                levelInfo.put("currentCycleAttemptCount", progress.getCurrentCycleAttemptCount() != null ? progress.getCurrentCycleAttemptCount() : 0);
                levelInfo.put("attemptCount", progress.getTotalAttemptCount() != null ? progress.getTotalAttemptCount() : 0);
            } else {
                levelInfo.put("levelStatus", "LOCKED");
                levelInfo.put("learningStatus", "NOT_STARTED");
                levelInfo.put("quizStatus", "LOCKED");
                levelInfo.put("assessmentStatus", "LOCKED");
                levelInfo.put("nextAction", null);
                levelInfo.put("totalAttemptCount", 0);
                levelInfo.put("currentCycleAttemptCount", 0);
                levelInfo.put("attemptCount", 0);
            }
            levelsInfo.add(levelInfo);
        }

        // Check course completion from enrollment
        boolean courseCompleted = courseEnrollmentRepository
                .findByCourse_CourseIdAndStudent_UserId(courseId, studentId)
                .map(e -> Boolean.TRUE.equals(e.getCompleted()))
                .orElse(false);

        Map<String, Object> dashboard = new LinkedHashMap<>();
        dashboard.put("courseId", courseId);
        dashboard.put("encryptedId", com.miniprojects.learnandassessportal.security.UrlEncryptionService.encryptCourseStatic(courseId));
        dashboard.put("isEnrolled", courseEnrollmentRepository.findByCourse_CourseIdAndStudent_UserId(courseId, studentId).isPresent());
        dashboard.put("title", course.getTitle());
        dashboard.put("description", course.getDescription());
        dashboard.put("category", course.getCategory());
        dashboard.put("thumbnail", course.getThumbnail());
        dashboard.put("totalLevels", totalLevels);
        dashboard.put("completedLevels", completedCount);
        dashboard.put("progressPercent", progressPercent);
        dashboard.put("courseCompleted", courseCompleted);
        dashboard.put("levels", levelsInfo);
        return dashboard;
    }

    // ────────────────────────────────────────────────────────────────
    // Private helpers
    // ────────────────────────────────────────────────────────────────

    /**
     * Modules whose learning content belongs to the given level (Module.level FK).
     * A level is parented over its linked modules; its lessons are the union of
     * those modules' lessons under the unified per-level learning model.
     */
    private List<Module> getLevelModules(Long levelId) {
        return moduleRepository.findByLevel_LevelId(levelId);
    }

    /**
     * Get progress record that the student is allowed to modify.
     * Blocks LOCKED levels and verifies enrollment.
     * NOTE: For reattempt approval, use approveReattempt() directly instead.
     */
    private LevelProgress getAccessibleProgress(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not enrolled in this level"));

        if (progress.getProgressStatus() == LevelProgress.ProgressStatus.BLOCKED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This level is blocked by a confirmed decision. Contact the course instructor.");
        }
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.LOCKED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This level is currently locked. Complete the previous level first.");
        }

        // Verify enrollment
        if (!courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                progress.getCourse().getCourseId(), studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not enrolled in this course");
        }

        return progress;
    }

    /**
     * Verify a level is accessible for read operations (not locked).
     * Does not require write permissions, just checks the student can view this level.
     */
    @Transactional(readOnly = true)
    public void assertLevelReadable(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not enrolled in this level"));

        // Verify enrollment
        if (!courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                progress.getCourse().getCourseId(), studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not enrolled in this course");
        }

        // Allow reading for non-locked levels (AVAILABLE, IN_PROGRESS, COMPLETED)
        // Locked levels can still show the dashboard (to display "locked" state) but not content
    }

    @Transactional(readOnly = true)
    public boolean isLevelContentAccessible(Integer studentId, Long levelId) {
        Optional<LevelProgress> opt = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId);
        if (opt.isEmpty()) return false;
        LevelProgress progress = opt.get();
        if (progress.getProgressStatus() == LevelProgress.ProgressStatus.BLOCKED) return false;
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.LOCKED) return false;
        return courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                progress.getCourse().getCourseId(), studentId);
    }

    /**
     * Verify a level's content (learning, quiz, assessment) is accessible.
     * This is stricter than assertLevelReadable — LOCKED levels cannot access content.
     */
    @Transactional(readOnly = true)
    public void assertLevelContentAccessible(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not enrolled in this level"));

        if (progress.getLevel().getStatus() != CourseLevel.LevelStatus.PUBLISHED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This level is not published");
        }
        if (progress.getProgressStatus() == LevelProgress.ProgressStatus.BLOCKED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This level is blocked by a confirmed decision. Contact the course instructor.");
        }
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.LOCKED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This level is currently locked. Complete the previous level first.");
        }

        // Verify enrollment
        if (!courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                progress.getCourse().getCourseId(), studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not enrolled in this course");
        }
    }

    /**
     * Release the next PUBLISHED level after the completed one. Draft and archived
     * levels are invisible to students, so they neither unlock nor block the chain;
     * the next published level is unlocked instead.
     */
    private void unlockNextLevel(Integer studentId, Long completedLevelId) {
        CourseLevel completedLevel = courseLevelRepository.findById(completedLevelId).orElse(null);
        if (completedLevel == null || completedLevel.getCourse() == null) return;

        Optional<CourseLevel> nextLevel = courseLevelRepository
                .findByCourse_CourseIdOrderByLevelNumberAsc(completedLevel.getCourse().getCourseId()).stream()
                .filter(candidate -> candidate.getLevelNumber() != null
                        && candidate.getLevelNumber() > completedLevel.getLevelNumber()
                        && candidate.getStatus() == CourseLevel.LevelStatus.PUBLISHED)
                .findFirst();

        if (nextLevel.isPresent()) {
            LevelProgress nextProgress = levelProgressRepository
                    .findByLevel_LevelIdAndStudent_UserId(nextLevel.get().getLevelId(), studentId).orElse(null);

            if (nextProgress != null && nextProgress.getLevelStatus() == LevelProgress.LevelOverallStatus.LOCKED) {
                nextProgress.setLevelStatus(LevelProgress.LevelOverallStatus.AVAILABLE);
                nextProgress.setUpdatedAt(LocalDateTime.now());
                levelProgressRepository.save(nextProgress);
                log.info("Unlocked level {} for student {}", nextLevel.get().getLevelId(), studentId);
            }
        }
    }

    /**
     * Determine the next valid action for a student at their current level state.
     * This is the single source of truth for what the student should do next.
     */
    public String determineNextAction(LevelProgress progress) {
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED) {
            return "CONTINUE_TO_NEXT_LEVEL";
        }
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.LOCKED) {
            return null;
        }
        if (progress.getLearningStatus() != LevelProgress.LearningStatus.COMPLETED) {
            return "CONTINUE_LEARNING";
        }
        if (progress.getQuizStatus() == LevelProgress.QuizStatus.LOCKED
                || progress.getQuizStatus() == LevelProgress.QuizStatus.AVAILABLE) {
            return "TAKE_QUIZ";
        }
        if (progress.getQuizStatus() == LevelProgress.QuizStatus.FAILED
                || progress.getQuizStatus() == LevelProgress.QuizStatus.ATTEMPTS_EXHAUSTED) {
            return "RETAKE_QUIZ";
        }
        if (progress.getQuizStatus() == LevelProgress.QuizStatus.PASSED
                && (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.ELIGIBLE
                    || progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.BOOKING_REQUIRED)) {
            if (isAssessmentCooldownActive(progress.getStudent().getUserId(), progress.getLevel().getLevelId())) {
                return "COOLDOWN_ACTIVE";
            }
            return "BOOK_ASSESSMENT";
        }
        if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.BOOKED) {
            return "VIEW_BOOKING";
        }
        if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.IN_PROGRESS) {
            return "VIEW_ASSESSMENT";
        }
        if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.SUBMITTED
                || progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.EVALUATING) {
            // Manual Correction — result awaits the instructor verdict.
            return "VIEW_SUBMITTED_RESULT";
        }
        if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.PASSED) {
            // Shouldn't reach here if level is COMPLETED, but handle gracefully
            return "CONTINUE_TO_NEXT_LEVEL";
        }
        if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.FAILED) {
            // Legacy state (pre-V062 reset): a failed assessment is always re-attemptable
            // now — auto-eligible, or learning+quiz reset at the per-cycle cap.
            return "BOOK_REATTEMPT";
        }
        return null;
    }
}
