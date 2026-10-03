package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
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

    // ────────────────────────────────────────────────────────────────
    // Level CRUD
    // ────────────────────────────────────────────────────────────────

    @Transactional
    public CourseLevel createLevel(Integer courseId, CourseLevel level) {
        if (level == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Level data is required");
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
        return courseLevelRepository.save(level);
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
        return courseLevelRepository.save(level);
    }

    @Transactional
    public void deleteLevel(Long levelId) {
        CourseLevel level = getLevelById(levelId);
        levelProgressRepository.deleteByLevel_LevelId(levelId);
        courseLevelRepository.delete(level);
    }

    // ────────────────────────────────────────────────────────────────
    // Level Progress Management
    // ────────────────────────────────────────────────────────────────

    /**
     * Initialize level progress for a student when they enroll in a course.
     * Only the first level is AVAILABLE, all others are LOCKED.
     */
    @Transactional
    public void initializeCourseProgress(Integer courseId, Integer studentId) {
        List<CourseLevel> levels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId);
        if (levels.isEmpty()) return;

        com.miniprojects.learnandassessportal.model.Course course = levels.get(0).getCourse();
        User student = userRepository.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));

        for (int i = 0; i < levels.size(); i++) {
            CourseLevel level = levels.get(i);
            if (!levelProgressRepository.existsByLevel_LevelIdAndStudent_UserId(level.getLevelId(), studentId)) {
                LevelProgress.LevelOverallStatus initialStatus = (i == 0) ?
                        LevelProgress.LevelOverallStatus.AVAILABLE :
                        LevelProgress.LevelOverallStatus.LOCKED;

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

        // SERVER-AUTHORITATIVE: Verify the actual latest SCORED quiz attempt for this
        // student + quiz instead of trusting the frontend-reported percentage.
        // (In-progress attempts have submittedAt NULL and percentage 0 — excluded.)
        if (quizId != null) {
            List<QuizAttempt> attempts = quizAttemptRepository
                    .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNotNullOrderByAttemptDateDesc(studentId, quizId);
            if (!attempts.isEmpty()) {
                QuizAttempt latestAttempt = attempts.get(0);
                Double actualPercentage = latestAttempt.getPercentage();
                if (actualPercentage != null) {
                    // Use the server-verified percentage
                    reportedPercentage = actualPercentage;
                }
            }
        }

        if (reportedPercentage == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quiz percentage could not be determined");
        }

        if (reportedPercentage >= passPercent) {
            progress.setQuizStatus(LevelProgress.QuizStatus.PASSED);
            progress.setAssessmentStatus(LevelProgress.AssessmentStatus.ELIGIBLE);
        } else {
            progress.setQuizStatus(LevelProgress.QuizStatus.FAILED);
        }

        progress.setUpdatedAt(LocalDateTime.now());
        return levelProgressRepository.save(progress);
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
        // Check 1-day (24-hour) cooldown after failed assessment
        if (isAssessmentCooldownActive(studentId, levelId)) {
            return false;
        }
        return true;
    }

    /**
     * Check if a student is in the 1-day (24 hours) booking cooldown period after failing an assessment,
     * being absent, or not attending the test during their booked slot.
     */
    @Transactional(readOnly = true)
    public boolean isAssessmentCooldownActive(Integer studentId, Long levelId) {
        if (levelId == null || studentId == null) return false;
        Assessment assessment = assessmentRepository.findFirstByLevel_LevelIdOrderByCreatedAtDesc(levelId).orElse(null);
        if (assessment == null) return false;

        LocalDateTime now = LocalDateTime.now();

        // 1. Check if latest assessment result was failed
        Optional<AssessmentResult> latestResultOpt = assessmentResultRepository
                .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(assessment.getAssessmentId(), studentId);
        if (latestResultOpt.isPresent()) {
            AssessmentResult result = latestResultOpt.get();
            double passMarks = assessment.getPassMarks() != null ? assessment.getPassMarks() : 50.0;
            boolean isFailed = result.getFinalStatus() == AssessmentResult.FinalStatus.NOT_CLEARED
                    || result.getFinalStatus() == AssessmentResult.FinalStatus.BLOCKED
                    || (result.getFinalStatus() != AssessmentResult.FinalStatus.CLEARED && result.getPercentage() < passMarks);

            if (isFailed && result.getCompletedAt() != null) {
                LocalDateTime cooldownEnd = result.getCompletedAt().plusHours(24);
                if (now.isBefore(cooldownEnd)) {
                    return true;
                }
            }
        }

        // 2. Check if student had a booking whose slot ended / expired / student was absent / not attended without passing
        var latestBookingOpt = studentBookingRepository
                .findTopByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(studentId, assessment.getAssessmentId());
        if (latestBookingOpt.isPresent()) {
            StudentBooking booking = latestBookingOpt.get();
            LocalDateTime slotEnd = booking.getSlot() != null ? booking.getSlot().getEndDateTime() : null;
            LocalDateTime referenceTime = slotEnd != null ? slotEnd : booking.getUpdatedAt();

            boolean isUnattendedOrExpired = booking.getStatus() == StudentBooking.BookingStatus.EXPIRED
                    || booking.getStatus() == StudentBooking.BookingStatus.CANCELLED
                    || (slotEnd != null && now.isAfter(slotEnd));

            boolean hasPassed = latestResultOpt.isPresent()
                    && (latestResultOpt.get().getFinalStatus() == AssessmentResult.FinalStatus.CLEARED
                        || (latestResultOpt.get().getPercentage() >= (assessment.getPassMarks() != null ? assessment.getPassMarks() : 50.0)));

            if (isUnattendedOrExpired && !hasPassed && referenceTime != null) {
                LocalDateTime cooldownEnd = referenceTime.plusHours(24);
                if (now.isBefore(cooldownEnd)) {
                    return true;
                }
            }
        }

        return false;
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

            // Check if this was the final level — if so, mark course enrollment as completed
            CourseLevel completedLevel = progress.getLevel();
            Optional<CourseLevel> nextLevelOpt = courseLevelRepository
                    .findByCourse_CourseIdAndLevelNumber(completedLevel.getCourse().getCourseId(), completedLevel.getLevelNumber() + 1);
            if (nextLevelOpt.isEmpty()) {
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

            // Reattempt policy (V062): level.attemptLimit is the per-cycle cap. Counters
            // are incremented at booking time (registerAssessmentAttempt), so at fail time
            // currentCycleAttemptCount already includes this failed attempt.
            int used = progress.getCurrentCycleAttemptCount() == null
                    ? 0 : progress.getCurrentCycleAttemptCount();
            boolean exhausted = level.getAttemptLimit() != null && level.getAttemptLimit() >= 1
                    && used >= level.getAttemptLimit();

            if (exhausted) {
                // Per-cycle cap reached — reset the level's learning + quiz so the student
                // can redo the CURRENT level in a fresh cycle (cycle++). All attempts,
                // results, submissions, proctoring and audit history are preserved.
                progress = resetLevelForRedo(studentId, levelId,
                        "Per-cycle attempt cap reached (cycle " + progress.getCurrentAttemptCycle()
                                + ", " + used + "/" + level.getAttemptLimit() + ")");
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
                        used, level.getAttemptLimit() == null ? "unlimited" : level.getAttemptLimit());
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
        if (progress.getAssessmentStatus() != LevelProgress.AssessmentStatus.BOOKED) {
            return progress;
        }
        // Defensive: never reopen a level whose outcome is already settled.
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED
                || progress.getProgressStatus() == LevelProgress.ProgressStatus.CLEARED
                || progress.getProgressStatus() == LevelProgress.ProgressStatus.BLOCKED) {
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

        if (!hasAnyActiveBooking) {
            progress.setAssessmentStatus(LevelProgress.AssessmentStatus.ELIGIBLE);
            progress.setUpdatedAt(LocalDateTime.now());
            progress = levelProgressRepository.save(progress);
            log.info("Reconciled stale BOOKED -> ELIGIBLE for student {} level {} (no active booking)",
                    studentId, levelId);
        }
        return progress;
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
    public int registerAssessmentAttempt(Integer studentId, Long levelId) {
        if (levelId == null) {
            return 1;
        }
        LevelProgress progress = levelProgressRepository
                .findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
        if (progress == null) {
            return 1;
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
     * Per-cycle booking gate used as a backstop at booking time: the student may
     * book another attempt in the CURRENT cycle only while the per-cycle cap
     * ({@code course_levels.attemptLimit}) is not reached. A NULL / unlimited cap,
     * a missing progress row, and level-less assessments always allow booking
     * (legacy no-cap paths).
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
        CourseLevel level = progress.getLevel();
        if (level.getAttemptLimit() == null || level.getAttemptLimit() < 1) {
            return true;
        }
        int cycleUsed = progress.getCurrentCycleAttemptCount() == null ? 0 : progress.getCurrentCycleAttemptCount();
        return cycleUsed < level.getAttemptLimit();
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


    @Transactional(readOnly = true)
    public Map<String, Object> getCourseDashboard(Integer studentId, Integer courseId) {
        com.miniprojects.learnandassessportal.model.Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));

        List<CourseLevel> levels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId);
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
            Map<String, Object> levelInfo = new LinkedHashMap<>();
            levelInfo.put("levelId", level.getLevelId());
            levelInfo.put("levelNumber", level.getLevelNumber());
            levelInfo.put("title", level.getTitle());
            levelInfo.put("description", level.getDescription());
            levelInfo.put("concepts", level.getConcepts());
            levelInfo.put("hasQuiz", levelHasPublishedQuiz(level.getLevelId()));

            if (progress != null) {
                levelInfo.put("levelStatus", progress.getLevelStatus().name());
                levelInfo.put("learningStatus", progress.getLearningStatus().name());
                levelInfo.put("quizStatus", progress.getQuizStatus().name());
                levelInfo.put("assessmentStatus", progress.getAssessmentStatus().name());
                levelInfo.put("nextAction", determineNextAction(progress));
                levelInfo.put("completedAt", progress.getCompletedAt());
            } else {
                levelInfo.put("levelStatus", "LOCKED");
                levelInfo.put("learningStatus", "NOT_STARTED");
                levelInfo.put("quizStatus", "LOCKED");
                levelInfo.put("assessmentStatus", "LOCKED");
                levelInfo.put("nextAction", null);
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

    private void unlockNextLevel(Integer studentId, Long completedLevelId) {
        CourseLevel completedLevel = courseLevelRepository.findById(completedLevelId).orElse(null);
        if (completedLevel == null) return;

        Optional<CourseLevel> nextLevel = courseLevelRepository
                .findByCourse_CourseIdAndLevelNumber(completedLevel.getCourse().getCourseId(), completedLevel.getLevelNumber() + 1);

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
    private String determineNextAction(LevelProgress progress) {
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
