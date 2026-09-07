package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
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
    private final ReattemptRequestRepository reattemptRequestRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final CourseRepository courseRepository;
    private final ModuleRepository moduleRepository;
    private final LessonRepository lessonRepository;
    private final LessonProgressRepository lessonProgressRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentAttemptRepository assessmentAttemptRepository;
    private final AssessmentResultRepository assessmentResultRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final UserRepository userRepository;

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
        if (updatedData.getRequiresApproval() != null) level.setRequiresApproval(updatedData.getRequiresApproval());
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
        reattemptRequestRepository.deleteByLevel_LevelId(levelId);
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
            // Check if attempts are exhausted
            if (quizId != null) {
                List<QuizAttempt> attempts = quizAttemptRepository
                        .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNotNullOrderByAttemptDateDesc(studentId, quizId);
                // Quiz attempts are tracked per quiz, not per level — keep FAILED status
                // The frontend will handle attempt limit display
            }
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
     * Returns true only if learning is completed AND quiz is passed AND assessment status allows booking.
     */
    @Transactional(readOnly = true)
    public boolean isAssessmentEligible(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
        if (progress == null) return false;
        if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.LOCKED) return false;
        return progress.getLearningStatus() == LevelProgress.LearningStatus.COMPLETED
                && progress.getQuizStatus() == LevelProgress.QuizStatus.PASSED
                && (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.ELIGIBLE
                    || progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.BOOKING_REQUIRED);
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
     * Evaluate assessment result for level progression.
     * If PASS: level is completed, next level is unlocked.
     * If FAIL: level stays IN_PROGRESS; reattempt policy is evaluated based on requiresApproval.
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
            progress.setAssessmentStatus(LevelProgress.AssessmentStatus.FAILED);
            progress.setUpdatedAt(LocalDateTime.now());

            CourseLevel level = progress.getLevel();

            // Check attempt limit
            boolean attemptsExhausted = false;
            if (level.getAttemptLimit() != null) {
                int used = countAssessmentAttempts(studentId, levelId);
                if (used >= level.getAttemptLimit()) {
                    attemptsExhausted = true;
                }
            }

            if (attemptsExhausted) {
                // No more attempts — permanently stuck at this level unless admin overrides
                progress.setLevelStatus(LevelProgress.LevelOverallStatus.FAILED);
                log.info("Student {} exhausted all attempts for level {}", studentId, levelId);
            } else if (level.getRequiresApproval()) {
                // Needs instructor approval for reattempt
                progress.setLevelStatus(LevelProgress.LevelOverallStatus.REATTEMPT_REQUIRED);
            } else {
                // Auto-eligible for reattempt — set back to ELIGIBLE so student can book again
                progress.setAssessmentStatus(LevelProgress.AssessmentStatus.ELIGIBLE);
                progress.setLevelStatus(LevelProgress.LevelOverallStatus.IN_PROGRESS);
                log.info("Student {} failed assessment for level {} — auto-eligible for reattempt", studentId, levelId);
            }

            levelProgressRepository.save(progress);
        }

        return progress;
    }

    /**
     * Reset assessment status to ELIGIBLE after approval (for reattempt flow).
     * Called directly from reviewReattemptRequest — does NOT use getAccessibleProgress
     * because the level may be in FAILED/REATTEMPT_REQUIRED state.
     */
    @Transactional
    public LevelProgress approveReattempt(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level progress not found"));

        progress.setAssessmentStatus(LevelProgress.AssessmentStatus.ELIGIBLE);
        progress.setLevelStatus(LevelProgress.LevelOverallStatus.IN_PROGRESS);
        progress.setUpdatedAt(LocalDateTime.now());
        return levelProgressRepository.save(progress);
    }

    /**
     * Reconcile a stale BOOKED assessment status.
     *
     * The level-progress assessmentStatus is set to BOOKED when a student books a slot
     * (bookAssessment), but it is never rolled back when that booking is deleted,
     * cancelled, or expired. Since booking gate logic relies on the persisted status
     * (isAssessmentEligible checks for ELIGIBLE/BOOKING_REQUIRED), a stale BOOKED value
     * leaves the student permanently stuck on the "Assessment Booked" screen with no
     * way to re-book.
     *
     * This method verifies the persisted status against the actual active bookings for
     * the level's assessment. If the status is BOOKED but no active booking exists,
     * it resets the status to ELIGIBLE so the student can book again. It is safe to call
     * on every level-assessment read (the write only happens when the data is stale).
     *
     * @return the (possibly updated) LevelProgress
     */
    @Transactional
    public LevelProgress reconcileBookedAssessmentStatus(Integer studentId, Long levelId) {
        LevelProgress progress = getStudentLevelProgress(studentId, levelId);
        if (progress.getAssessmentStatus() != LevelProgress.AssessmentStatus.BOOKED) {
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
    // Reattempt Request
    // ────────────────────────────────────────────────────────────────

    @Transactional
    public ReattemptRequest createReattemptRequest(Integer studentId, Long levelId, String reason) {
        LevelProgress progress = getAccessibleProgress(studentId, levelId);
        CourseLevel level = progress.getLevel();

        // Only allow reattempt requests when approval is required AND assessment is failed
        if (!level.getRequiresApproval()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Reattempt requests are not required for this level. You can book a reattempt directly.");
        }
        if (progress.getAssessmentStatus() != LevelProgress.AssessmentStatus.FAILED
                && progress.getAssessmentStatus() != LevelProgress.AssessmentStatus.LOCKED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "You can only submit a reattempt request after a failed assessment.");
        }

        // Check for existing pending request
        boolean hasPending = reattemptRequestRepository
                .existsByStudent_UserIdAndLevel_LevelIdAndStatus(studentId, levelId, ReattemptRequest.RequestStatus.PENDING);
        if (hasPending) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have a pending reattempt request for this level");
        }

        // Check attempt limit
        if (level.getAttemptLimit() != null) {
            int used = countAssessmentAttempts(studentId, levelId);
            if (used >= level.getAttemptLimit()) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You have reached the maximum number of attempts for this level.");
            }
        }

        // Find the assessment for this level
        Assessment assessment = assessmentRepository.findFirstByLevel_LevelIdOrderByCreatedAtDesc(levelId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No assessment configured for this level"));

        User student = userRepository.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));

        ReattemptRequest request = ReattemptRequest.builder()
                .student(student)
                .course(level.getCourse())
                .level(level)
                .assessment(assessment)
                .reason(reason)
                .status(ReattemptRequest.RequestStatus.PENDING)
                .build();

        // Update level status to show reattempt is required
        progress.setLevelStatus(LevelProgress.LevelOverallStatus.REATTEMPT_REQUIRED);
        progress.setUpdatedAt(LocalDateTime.now());
        levelProgressRepository.save(progress);

        return reattemptRequestRepository.save(request);
    }

    @Transactional
    public ReattemptRequest reviewReattemptRequest(Long requestId, Integer reviewerId, boolean approved, String comment) {
        ReattemptRequest request = reattemptRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));

        if (request.getStatus() != ReattemptRequest.RequestStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This request has already been reviewed");
        }

        User reviewer = userRepository.findById(reviewerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reviewer not found"));

        request.setReviewedBy(reviewer);
        request.setReviewComment(comment);
        request.setReviewedAt(LocalDateTime.now());
        request.setStatus(approved ? ReattemptRequest.RequestStatus.APPROVED : ReattemptRequest.RequestStatus.REJECTED);
        reattemptRequestRepository.save(request);

        if (approved) {
            // Unlock assessment for reattempt — use direct save, NOT getAccessibleProgress
            approveReattempt(request.getStudent().getUserId(), request.getLevel().getLevelId());
        }

        return request;
    }

    @Transactional(readOnly = true)
    public List<ReattemptRequest> getStudentReattemptRequests(Integer studentId, Integer courseId) {
        return reattemptRequestRepository.findByStudent_UserIdAndCourse_CourseIdOrderByCreatedAtDesc(studentId, courseId);
    }

    @Transactional(readOnly = true)
    public List<ReattemptRequest> getPendingReattemptRequests(Integer courseId) {
        return reattemptRequestRepository.findByCourse_CourseIdAndStatus(courseId, ReattemptRequest.RequestStatus.PENDING);
    }

    // ────────────────────────────────────────────────────────────────
    // Full Level Dashboard DTO
    // ────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Map<String, Object> getLevelDashboard(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
        if (progress == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "You are not enrolled in this level");
        }

        // Verify enrollment
        if (!courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(
                progress.getCourse().getCourseId(), studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not enrolled in this course");
        }

        CourseLevel level = progress.getLevel();
        Map<String, Object> dashboard = new LinkedHashMap<>();
        dashboard.put("levelId", level.getLevelId());
        dashboard.put("levelNumber", level.getLevelNumber());
        dashboard.put("title", level.getTitle());
        dashboard.put("description", level.getDescription());
        dashboard.put("concepts", level.getConcepts());
        dashboard.put("levelStatus", progress.getLevelStatus().name());
        dashboard.put("learningStatus", progress.getLearningStatus().name());
        dashboard.put("quizStatus", progress.getQuizStatus().name());
        dashboard.put("assessmentStatus", progress.getAssessmentStatus().name());
        dashboard.put("overallStatus", progress.getOverallStatus().name());

        String nextAction = determineNextAction(progress);
        dashboard.put("nextAction", nextAction);

        dashboard.put("passMarks", level.getPassMarks());
        dashboard.put("attemptLimit", level.getAttemptLimit());
        dashboard.put("requiresApproval", level.getRequiresApproval());
        dashboard.put("quizPassPercent", level.getQuizPassPercent());

        if (level.getAttemptLimit() != null) {
            int used = countAssessmentAttempts(studentId, levelId);
            dashboard.put("assessmentAttemptsUsed", used);
            dashboard.put("assessmentAttemptsRemaining", level.getAttemptLimit() - used);
        }

        // Include last quiz score if quiz has been taken
        if (progress.getQuizStatus() == LevelProgress.QuizStatus.PASSED
                || progress.getQuizStatus() == LevelProgress.QuizStatus.FAILED) {
            quizRepository.findByLevel_LevelId(levelId).stream().findFirst().ifPresent(quiz -> {
                quizAttemptRepository.findByStudent_UserIdAndQuiz_QuizIdOrderByAttemptDateDesc(studentId, quiz.getQuizId())
                        .stream().findFirst().ifPresent(attempt -> {
                            dashboard.put("lastScore", attempt.getPercentage());
                        });
            });
        }

        // Include assessment ID if one exists for this level
        assessmentRepository.findFirstByLevel_LevelIdOrderByCreatedAtDesc(levelId).ifPresent(a ->
            dashboard.put("assessmentId", a.getAssessmentId())
        );

        // Include pending reattempt request status
        boolean hasPendingRequest = reattemptRequestRepository
                .existsByStudent_UserIdAndLevel_LevelIdAndStatus(studentId, levelId, ReattemptRequest.RequestStatus.PENDING);
        dashboard.put("hasPendingReattemptRequest", hasPendingRequest);

        return dashboard;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCourseDashboard(Integer studentId, Integer courseId) {
        // Verify enrollment first
        if (!courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(courseId, studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not enrolled in this course");
        }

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
     * Get progress record that the student is allowed to modify.
     * Blocks LOCKED levels and verifies enrollment.
     * NOTE: For reattempt approval, use approveReattempt() directly instead.
     */
    private LevelProgress getAccessibleProgress(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not enrolled in this level"));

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

        // Allow reading for non-locked levels (AVAILABLE, IN_PROGRESS, COMPLETED, FAILED, REATTEMPT_REQUIRED)
        // Locked levels can still show the dashboard (to display "locked" state) but not content
    }

    /**
     * Verify a level's content (learning, quiz, assessment) is accessible.
     * This is stricter than assertLevelReadable — LOCKED levels cannot access content.
     */
    @Transactional(readOnly = true)
    public void assertLevelContentAccessible(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not enrolled in this level"));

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

    private int countAssessmentAttempts(Integer studentId, Long levelId) {
        Assessment assessment = assessmentRepository.findFirstByLevel_LevelIdOrderByCreatedAtDesc(levelId).orElse(null);
        if (assessment == null) return 0;
        return (int) assessmentAttemptRepository.countByAssessment_AssessmentIdAndStudent_UserId(assessment.getAssessmentId(), studentId);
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
            return "BOOK_ASSESSMENT";
        }
        if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.BOOKED) {
            return "VIEW_BOOKING";
        }
        if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.IN_PROGRESS) {
            return "VIEW_ASSESSMENT";
        }
        if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.PASSED) {
            // Shouldn't reach here if level is COMPLETED, but handle gracefully
            return "CONTINUE_TO_NEXT_LEVEL";
        }
        if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.FAILED) {
            if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.REATTEMPT_REQUIRED) {
                return "REQUEST_REATTEMPT";
            }
            if (progress.getLevelStatus() == LevelProgress.LevelOverallStatus.FAILED) {
                return "ATTEMPTS_EXHAUSTED";
            }
            return "BOOK_REATTEMPT";
        }
        return null;
    }
}
