package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.CourseWithLevelsResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseEnrollment;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.LevelProgress;
import com.miniprojects.learnandassessportal.model.Quiz;
import com.miniprojects.learnandassessportal.model.QuizAttempt;
import com.miniprojects.learnandassessportal.model.QuizAttemptQuestion;
import com.miniprojects.learnandassessportal.model.Question;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.LevelProgressRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.BookingNoticeService;
import com.miniprojects.learnandassessportal.service.LevelProgressionService;
import com.miniprojects.learnandassessportal.service.QuizService;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Student-facing API for the level-wise learning and assessment flow.
 * All endpoints enforce: authentication, enrollment, level eligibility server-side.
 */
@RestController
@RequestMapping("/api/student")
@RequiredArgsConstructor
public class StudentLevelController {

    private final LevelProgressionService levelProgressionService;
    /** Configured post-slot notice window (Admin setting, Asia/Kolkata). */
    private final BookingNoticeService bookingNoticeService;
    private final CourseLevelRepository courseLevelRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final CourseRepository courseRepository;
    private final ModuleRepository moduleRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentAttemptRepository assessmentAttemptRepository;
    private final AssessmentResultRepository assessmentResultRepository;
    private final UserRepository userRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final QuizService quizService;
    private final LevelProgressRepository levelProgressRepository;

    // ─── Available Courses ────────────────────────────────────────────

    /**
     * GET /api/student/available-courses
     * List all published courses with level count and enrollment status.
     */
    @GetMapping("/available-courses")
    public ResponseEntity<List<CourseWithLevelsResponse>> getAvailableCourses(
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        List<Course> allCourses = courseRepository.findAll();
        List<CourseEnrollment> myEnrollments = courseEnrollmentRepository.findByStudent_UserId(student.getUserId());
        Set<Integer> enrolledCourseIds = myEnrollments.stream()
                .map(e -> e.getCourse().getCourseId()).collect(Collectors.toSet());

        List<CourseWithLevelsResponse> response = new ArrayList<>();
        for (Course course : allCourses) {
            List<CourseLevel> levels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(course.getCourseId());
            long publishedLevels = levels.stream().filter(l -> l.getStatus() == CourseLevel.LevelStatus.PUBLISHED).count();
            boolean isEnrolled = enrolledCourseIds.contains(course.getCourseId());

            // A course with no PUBLISHED level has no content a student could open:
            // draft levels are hidden and their modules/lessons are gated. Listing it
            // (and allowing enrollment) produced an "enrolled but empty course" dead
            // end. Already-enrolled students still see their course so its progress
            // stays reachable; the catalog only advertises courses with content.
            if (publishedLevels == 0 && !isEnrolled) {
                continue;
            }

            CourseWithLevelsResponse.CourseWithLevelsResponseBuilder builder = CourseWithLevelsResponse.builder()
                    .courseId(course.getCourseId())
                    .title(course.getTitle())
                    .description(course.getDescription())
                    .category(course.getCategory())
                    .thumbnail(course.getThumbnail())
                    .instructorName(course.getInstructor() != null ? course.getInstructor().getFullName() : null)
                    .enrolled(isEnrolled)
                    .totalLevels((int) publishedLevels)
                    .enrollmentStatus(isEnrolled ? "REGISTERED" : "NOT_REGISTERED");

            if (isEnrolled) {
                // Get progress
                levelProgressionService.ensureCourseProgress(course.getCourseId(), student.getUserId());
                List<LevelProgress> progressList = levelProgressionService.getStudentCourseProgress(student.getUserId(), course.getCourseId())
                        .stream()
                        .filter(progress -> progress.getLevel().getStatus() == CourseLevel.LevelStatus.PUBLISHED)
                        .toList();
                long completed = progressList.stream().filter(p -> p.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED).count();
                builder.completedLevels((int) completed)
                        .progressPercent(publishedLevels > 0 ? (int) Math.round((double) completed / publishedLevels * 100) : 0);

                // Find current level
                Optional<LevelProgress> current = progressList.stream()
                        .filter(p -> p.getLevelStatus() != LevelProgress.LevelOverallStatus.COMPLETED
                                && p.getLevelStatus() != LevelProgress.LevelOverallStatus.LOCKED)
                        .findFirst();
                current.ifPresent(cp -> {
                    builder.currentLevelNumber(cp.getLevel().getLevelNumber());
                    builder.currentLevelTitle(cp.getLevel().getTitle());
                });

                // Build level summaries
                List<CourseWithLevelsResponse.LevelSummary> levelSummaries = progressList.stream()
                        .map(this::toLevelSummary)
                        .collect(Collectors.toList());
                builder.levels(levelSummaries);
            } else {
                builder.completedLevels(0).progressPercent(0);
            }

            response.add(builder.build());
        }
        return ResponseEntity.ok(response);
    }

    // ─── My Courses ───────────────────────────────────────────────────

    /**
     * GET /api/student/my-courses
     * List enrolled courses with progress and level info.
     */
    @GetMapping("/my-courses")
    public ResponseEntity<List<CourseWithLevelsResponse>> getMyCourses(
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        List<CourseEnrollment> enrollments = courseEnrollmentRepository.findByStudent_UserId(student.getUserId());

        List<CourseWithLevelsResponse> response = new ArrayList<>();
        for (CourseEnrollment enrollment : enrollments) {
            Course course = enrollment.getCourse();
            List<CourseLevel> levels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(course.getCourseId()).stream()
                    .filter(level -> level.getStatus() == CourseLevel.LevelStatus.PUBLISHED)
                    .toList();
            int totalLevels = levels.size();
            Set<Long> publishedLevelIds = levels.stream()
                    .map(CourseLevel::getLevelId)
                    .collect(Collectors.toSet());
            levelProgressionService.ensureCourseProgress(course.getCourseId(), student.getUserId());
            List<LevelProgress> progressList = levelProgressionService.getStudentCourseProgress(student.getUserId(), course.getCourseId())
                    .stream()
                    .filter(progress -> publishedLevelIds.contains(progress.getLevel().getLevelId()))
                    .toList();

            long completedCount = progressList.stream()
                    .filter(p -> p.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED)
                    .count();

            Optional<LevelProgress> current = progressList.stream()
                    .filter(p -> p.getLevelStatus() != LevelProgress.LevelOverallStatus.COMPLETED
                            && p.getLevelStatus() != LevelProgress.LevelOverallStatus.LOCKED)
                    .findFirst();

            String enrollmentStatus = Boolean.TRUE.equals(enrollment.getCompleted()) ? "COMPLETED" : "IN_PROGRESS";

            List<CourseWithLevelsResponse.LevelSummary> levelSummaries = progressList.stream()
                    .map(this::toLevelSummary)
                    .collect(Collectors.toList());

            CourseWithLevelsResponse.CourseWithLevelsResponseBuilder builder = CourseWithLevelsResponse.builder()
                    .courseId(course.getCourseId())
                    .title(course.getTitle())
                    .description(course.getDescription())
                    .category(course.getCategory())
                    .thumbnail(course.getThumbnail())
                    .instructorName(course.getInstructor() != null ? course.getInstructor().getFullName() : null)
                    .enrolled(true)
                    .enrolledAt(enrollment.getEnrolledAt())
                    .totalLevels(totalLevels)
                    .completedLevels((int) completedCount)
                    .progressPercent(totalLevels > 0 ? (int) Math.round((double) completedCount / totalLevels * 100) : 0)
                    .enrollmentStatus(enrollmentStatus)
                    .levels(levelSummaries);

            current.ifPresent(cp -> {
                builder.currentLevelNumber(cp.getLevel().getLevelNumber());
                builder.currentLevelTitle(cp.getLevel().getTitle());
            });

            response.add(builder.build());
        }
        return ResponseEntity.ok(response);
    }

    // ─── Course Details with Levels ───────────────────────────────────

    /**
     * GET /api/student/courses/{courseId}/levels
     * Get detailed level progression for a specific course.
     */
    @GetMapping("/courses/{courseId}/levels")
    public ResponseEntity<Map<String, Object>> getCourseLevels(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);

        Map<String, Object> dashboard = levelProgressionService.getCourseDashboard(student.getUserId(), courseId);
        return ResponseEntity.ok(dashboard);
    }

    // ─── Level Quiz ──────────────────────────────────────────────────

    /**
     * GET /api/student/levels/{levelId}/quiz
     * Get quiz for a level (checks learning completion first).
     */
    @GetMapping("/levels/{levelId}/quiz")
    public ResponseEntity<Map<String, Object>> getLevelQuiz(
            @PathVariable Long levelId,
            @RequestParam(value = "reattempt", defaultValue = "false") boolean reattempt,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        // CRITICAL: Block access to quiz content for locked levels
        levelProgressionService.assertLevelContentAccessible(student.getUserId(), levelId);
        LevelProgress progress = levelProgressionService.getStudentLevelProgress(student.getUserId(), levelId);

        if (progress.getLearningStatus() != LevelProgress.LearningStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Complete the required learning content to unlock the quiz.");
        }

        CourseLevel level = progress.getLevel();
        com.miniprojects.learnandassessportal.model.Module linkedModule = findLinkedModuleForLevel(level);
        List<Quiz> quizzes = findPublishedQuizzesForLevel(levelId, linkedModule);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("levelId", levelId);
        result.put("quizStatus", progress.getQuizStatus().name());
        result.put("quizPassPercent", level.getQuizPassPercent());
        result.put("hasQuiz", !quizzes.isEmpty());
        if (linkedModule != null) {
            result.put("moduleId", linkedModule.getModuleId());
        }

        if (!quizzes.isEmpty()) {
            Quiz quiz = quizzes.get(0);
            result.put("quizId", quiz.getQuizId());
            result.put("quizTitle", quiz.getTitle());
            result.put("quizDescription", quiz.getDescription());

            // Server-authoritative per-attempt delivery: draw/persist a random subset
            // (Questions-Per-Attempt) for this student's in-progress attempt. Re-entry
            // returns the SAME frozen subset; scoring later uses exactly these questions.
            QuizAttempt attempt = quizService.beginLevelQuizAttempt(quiz.getQuizId(), student.getUserId(), reattempt);
            result.put("attemptId", attempt.getAttemptId());
            result.put("totalMarks", attempt.getTotalMarks());
            result.put("durationMinutes", quiz.getDurationMinutes());
            result.put("startedAt", attempt.getStartedAt());
            result.put("deadlineAt", attempt.getDeadlineAt());
            result.put("submitted", attempt.getSubmittedAt() != null);

            // Draw count = number of questions served for this attempt (frozen subset).
            List<QuizAttemptQuestion> drawn = quizService.getAttemptQuestions(attempt.getAttemptId());
            int drawnCount = drawn == null ? 0 : drawn.size();
            result.put("questionsPerAttempt", drawnCount);
            result.put("poolSize", drawnCount);
            result.put("questionCount", drawnCount);

            // Return sanitized questions (no correctAnswer) for the student.
            List<Map<String, Object>> questionList = new ArrayList<>();
            if (drawn != null) {
                for (QuizAttemptQuestion qaq : drawn) {
                    Question q = qaq.getQuestion();
                    Map<String, Object> qInfo = new LinkedHashMap<>();
                    qInfo.put("questionId", q.getQuestionId());
                    qInfo.put("questionText", q.getQuestionText());
                    qInfo.put("code", q.getCode());
                    qInfo.put("optionA", q.getOptionA());
                    qInfo.put("optionB", q.getOptionB());
                    qInfo.put("optionC", q.getOptionC());
                    qInfo.put("optionD", q.getOptionD());
                    qInfo.put("answer", qaq.getStudentAnswer());
                    questionList.add(qInfo);
                }
            }
            result.put("questions", questionList);

            // Count completed (scored) attempts for this quiz.
            List<QuizAttempt> attempts = quizAttemptRepository
                    .findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNotNullOrderByAttemptDateDesc(
                            student.getUserId(), quiz.getQuizId());
            result.put("attemptsMade", attempts.size());
            if (!attempts.isEmpty()) {
                result.put("lastScore", attempts.get(0).getPercentage());
            }
        } else {
            result.put("questions", List.of());
        }

        return ResponseEntity.ok(result);
    }

    /**
     * POST /api/student/levels/{levelId}/quiz/start
     *
     * Starts (or resumes) the level-quiz attempt and mints the server-authoritative
     * countdown from THIS click (STU-017: the timer must never start at page GET, so
     * reading instructions doesn't consume exam time). Idempotent + set-once: after a
     * refresh mid-attempt this returns the original startedAt/deadlineAt, so the timer
     * can never be extended by re-opening the start screen.
     */
    @PostMapping("/levels/{levelId}/quiz/start")
    public ResponseEntity<Map<String, Object>> startLevelQuiz(
            @PathVariable Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        levelProgressionService.assertLevelContentAccessible(student.getUserId(), levelId);
        LevelProgress progress = levelProgressionService.getStudentLevelProgress(student.getUserId(), levelId);
        if (progress.getLearningStatus() != LevelProgress.LearningStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Complete the required learning content to unlock the quiz.");
        }
        CourseLevel level = progress.getLevel();
        com.miniprojects.learnandassessportal.model.Module linkedModule = findLinkedModuleForLevel(level);
        List<Quiz> quizzes = findPublishedQuizzesForLevel(levelId, linkedModule);
        if (quizzes.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No quiz is configured for this level.");
        }
        QuizAttempt attempt = quizService.startLevelQuizAttempt(quizzes.get(0).getQuizId(), student.getUserId());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("attemptId", attempt.getAttemptId());
        body.put("startedAt", attempt.getStartedAt());
        body.put("deadlineAt", attempt.getDeadlineAt());
        body.put("durationMinutes", attempt.getQuiz().getDurationMinutes());
        body.put("submitted", attempt.getSubmittedAt() != null);
        return ResponseEntity.ok(body);
    }

    /** The module linked to a level (if any) — shared by GET /quiz and POST /quiz/start. */
    private com.miniprojects.learnandassessportal.model.Module findLinkedModuleForLevel(CourseLevel level) {
        return moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(level.getCourse().getCourseId())
                .stream()
                .filter(m -> m.getLevel() != null && m.getLevel().getLevelId().equals(level.getLevelId()))
                .findFirst().orElse(null);
    }

    /**
     * Published quizzes for a level: first by level, then by module. Deterministic when
     * multiple are published: the most recently created one (highest quizId) wins, so
     * every student sees the same quiz for a level.
     */
    private List<Quiz> findPublishedQuizzesForLevel(Long levelId,
            com.miniprojects.learnandassessportal.model.Module linkedModule) {
        List<Quiz> quizzes = quizRepository.findByLevel_LevelId(levelId).stream()
                .filter(q -> Boolean.TRUE.equals(q.getPublished()))
                .sorted(Comparator.comparing((Quiz q) -> q.getQuizId()).reversed())
                .toList();
        if (quizzes.isEmpty() && linkedModule != null) {
            quizzes = quizRepository.findByModule_ModuleId(linkedModule.getModuleId()).stream()
                    .filter(q -> Boolean.TRUE.equals(q.getPublished()))
                    .sorted(Comparator.comparing((Quiz q) -> q.getQuizId()).reversed())
                    .toList();
        }
        return quizzes;
    }

    /**
     * POST /api/student/levels/{levelId}/quiz/submit
     * Submit an in-progress level-quiz attempt. The attemptId binds the submission
     * to exactly the persisted question subset that was served to this student.
     * Scoring + per-question answer persistence happen server-side; the returned
     * pass/fail already reflects the level's quizPassPercent.
     */
    @PostMapping("/levels/{levelId}/quiz/submit")
    public ResponseEntity<Map<String, Object>> submitLevelQuiz(
            @PathVariable Long levelId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        levelProgressionService.assertLevelContentAccessible(student.getUserId(), levelId);

        Long attemptId = body.get("attemptId") != null
                ? ((Number) body.get("attemptId")).longValue()
                : null;
        if (attemptId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "attemptId is required");
        }

        // Resolve the quiz for this attempt server-side. The attempt is already
        // bound to the exact quiz that was served (see getLevelQuiz), so derive
        // the quizId from it rather than re-resolving by level/module order —
        // this is deterministic and immune to instructor re-publishing in between.
        QuizAttempt attempt = quizAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found"));
        Long quizId = attempt.getQuiz().getQuizId();

        @SuppressWarnings("unchecked")
        Map<Long, String> answers = body.get("answers") != null
                ? parseAnswers((Map<String, Object>) body.get("answers"))
                : Map.of();

        com.miniprojects.learnandassessportal.dto.QuizResultResponse res =
                quizService.submitLevelQuizAttempt(attemptId, quizId, student.getUserId(), answers);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("attemptId", attemptId);
        result.put("score", res.getScore());
        result.put("totalQuestions", res.getTotalQuestions());
        result.put("totalAttempted", res.getTotalAttempted());
        result.put("percentage", res.getPercentage());
        result.put("passed", res.isPassed());
        result.put("timeExpired", res.isTimeExpired());
        return ResponseEntity.ok(result);
    }

    private Map<Long, String> parseAnswers(Map<String, Object> raw) {
        Map<Long, String> out = new LinkedHashMap<>();
        if (raw == null) return out;
        raw.forEach((k, v) -> {
            try {
                out.put(Long.parseLong(k), v != null ? v.toString() : null);
            } catch (NumberFormatException ignored) {
                // skip non-numeric keys
            }
        });
        return out;
    }
    @PostMapping("/levels/{levelId}/quiz/evaluate")
    public ResponseEntity<Map<String, Object>> evaluateLevelQuiz(
            @PathVariable Long levelId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        LevelProgress progress = levelProgressionService.getStudentLevelProgress(student.getUserId(), levelId);

        if (progress.getLearningStatus() != LevelProgress.LearningStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Complete the required learning content before taking the quiz.");
        }

        // CRITICAL: Don't trust the frontend percentage — pass quizId for server validation
        Double percentage = body.get("percentage") != null ? ((Number) body.get("percentage")).doubleValue() : null;
        Object quizIdObj = body.get("quizId");
        Long quizId = quizIdObj != null ? ((Number) quizIdObj).longValue() : null;

        progress = levelProgressionService.evaluateLevelQuiz(student.getUserId(), levelId, quizId, percentage);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("quizStatus", progress.getQuizStatus().name());
        result.put("assessmentStatus", progress.getAssessmentStatus().name());
        result.put("levelStatus", progress.getLevelStatus().name());
        result.put("percentage", percentage);
        result.put("passed", progress.getQuizStatus() == LevelProgress.QuizStatus.PASSED);
        if (progress.getQuizStatus() == LevelProgress.QuizStatus.PASSED) {
            result.put("message", "Quiz passed! Assessment is now available.");
        } else {
            result.put("message", "Quiz not passed. Please review and try again.");
        }
        return ResponseEntity.ok(result);
    }

    // ─── Assessment Eligibility & Booking ─────────────────────────────

    /**
     * GET /api/student/levels/{levelId}/assessment
     * Get assessment info and eligibility for a level.
     */
    @GetMapping("/levels/{levelId}/assessment")
    public ResponseEntity<Map<String, Object>> getLevelAssessment(
            @PathVariable Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        // CRITICAL: Block access to assessment content for locked levels
        levelProgressionService.assertLevelContentAccessible(student.getUserId(), levelId);
        // Reconcile a stale BOOKED status (booking deleted/cancelled/expired) so the student
        // is not permanently stuck on "Assessment Booked" and can re-book when appropriate.
        LevelProgress progress = levelProgressionService.reconcileBookedAssessmentStatus(student.getUserId(), levelId);
        // The reconcile returns null when the student has no progress row for this level
        // (nothing to reconcile). assertLevelContentAccessible above already rejects that
        // case, so this is a guard against a future reordering turning it into a 500.
        if (progress == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not enrolled in this level");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("levelId", levelId);
        result.put("assessmentStatus", progress.getAssessmentStatus().name());

        // Unified per-level model: learning = lessons of the level's linked module(s),
        // then the level's (single overall) quiz, then the assessment. No course-wide
        // module/quiz scan; a level without a published quiz has no quiz gate.
        boolean hasQuiz = levelProgressionService.levelHasPublishedQuiz(levelId);
        boolean lessonsDone = levelProgressionService.areAllLevelLessonsCompleted(student.getUserId(), levelId);
        boolean learningCompleted = progress.getLearningStatus() == LevelProgress.LearningStatus.COMPLETED || lessonsDone;
        
        // Auto-heal learningStatus if all lessons are verified completed
        if (lessonsDone && progress.getLearningStatus() != LevelProgress.LearningStatus.COMPLETED) {
            progress.setLearningStatus(LevelProgress.LearningStatus.COMPLETED);
            progress = levelProgressRepository.save(progress);
        }

        boolean quizPassed = progress.getQuizStatus() == LevelProgress.QuizStatus.PASSED;

        // Auto-heal assessmentStatus to ELIGIBLE if both learning and quiz are completed
        if (learningCompleted && (!hasQuiz || quizPassed)) {
            if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.LOCKED) {
                progress.setAssessmentStatus(LevelProgress.AssessmentStatus.ELIGIBLE);
                progress = levelProgressRepository.save(progress);
            }
        }

        boolean levelEligible = (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.ELIGIBLE
                || progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.BOOKING_REQUIRED);
        boolean isEligible = (levelEligible || (learningCompleted && (!hasQuiz || quizPassed))) && learningCompleted && (!hasQuiz || quizPassed);

        result.put("eligible", isEligible);
        result.put("learningCompleted", learningCompleted);
        result.put("lessonsDone", lessonsDone);
        result.put("hasQuiz", hasQuiz);
        result.put("quizPassed", quizPassed);
        result.put("quizStatus", progress.getQuizStatus().name());

        // Find assessment for this level (deterministic when several papers share
        // the level: newest created wins, highest id breaks created_at ties).
        Assessment assessment = assessmentRepository.findFirstByLevel_LevelIdOrderByCreatedAtDescAssessmentIdDesc(levelId).orElse(null);
        if (assessment != null) {
            result.put("assessmentId", assessment.getAssessmentId());
            result.put("title", assessment.getTitle());
            result.put("description", assessment.getDescription());
            result.put("durationMinutes", assessment.getDurationMinutes());
            result.put("scheduledAt", assessment.getScheduledAt());

            // Attempt info — per-cycle model (V062): course_levels.attempt_limit is
            // the per-cycle cap (NOT a total); the counters are persisted on
            // level_progress and incremented at booking time by registerAssessmentAttempt.
            // The displayed limit is the EFFECTIVE cap (configured value, else the
            // business default of 5) — the same number the booking gate enforces.
            long attemptsUsed = assessmentAttemptRepository
                    .countByAssessment_AssessmentIdAndStudent_UserId(assessment.getAssessmentId(), student.getUserId());
            int cycleLimit = levelProgressionService.effectiveAttemptLimit(progress.getLevel());
            int cycleUsed = progress.getCurrentCycleAttemptCount() == null ? 0 : progress.getCurrentCycleAttemptCount();
            result.put("attemptsUsed", attemptsUsed);
            result.put("attemptLimit", cycleLimit);
            result.put("cycleAttemptLimit", cycleLimit);
            result.put("attemptCycle", progress.getCurrentAttemptCycle() == null ? 1 : progress.getCurrentAttemptCycle());
            result.put("cycleAttemptsUsed", cycleUsed);
            result.put("totalAttemptsUsed", progress.getTotalAttemptCount() == null ? 0 : progress.getTotalAttemptCount());
            result.put("attemptsRemaining", Math.max(0L, (long) cycleLimit - cycleUsed));

            // ── Booking cooldown ─────────────────────────────────────────────────
            // Backend is the SOLE source of expiry, resolved by the ONE shared
            // LevelProgressionService resolver (the same call the booking gate makes),
            // so the block and the countdown the student sees can never disagree. The
            // browser never computes a deadline; it only re-reads this payload (see the
            // level query's refetch interval) so the panel clears and Slot Booking
            // re-opens without a page refresh.
            LevelProgressionService.CooldownWindow cooldown =
                    levelProgressionService.resolveAssessmentCooldown(student.getUserId(), levelId);
            boolean isCooldownActive = cooldown.active();
            LocalDateTime cooldownEnd = cooldown.endsAt();
            String cooldownReason = cooldown.reason();
            final LocalDateTime istNow = AssessmentSlotTimeUtil.nowDateTime();

            // Find the latest result/booking for the past-booking detail block below.
            Optional<AssessmentResult> latestResultOpt = assessmentResultRepository
                    .findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                            assessment.getAssessmentId(), student.getUserId());
            var pastBookingOpt = studentBookingRepository
                    .findTopByStudent_UserIdAndAssessment_AssessmentIdOrderByBookedAtDesc(
                            student.getUserId(), assessment.getAssessmentId());

            // Always-present, backend-authored copy: the configured length plus the
            // expiry instants, so the panel never has to guess "1 day" or compute one.
            result.putAll(bookingNoticeService.noticeCopy(bookingNoticeService.noticeHours()));

            if (isCooldownActive && cooldownEnd != null) {
                isEligible = false; // Disable booking while the notice window runs
                result.put("isBookingCooldownActive", true);
                result.put("cooldownEndsAt", cooldownEnd.toString());
                result.put("cooldownReferenceTime", cooldown.referenceTime() != null ? cooldown.referenceTime().toString() : null);
                result.put("cooldownReason", cooldownReason);
                result.put("cooldownRemainingSeconds", bookingNoticeService.remainingSeconds(istNow, cooldownEnd));
                // Same instants under the notice keys the panel reads, so the copy and the
                // countdown can never come from two different clocks.
                result.put("noticeEndsAt", cooldownEnd.toString());
                result.put("noticeRemainingSeconds", bookingNoticeService.remainingSeconds(istNow, cooldownEnd));
                result.put("noticeActive", true);

                if (pastBookingOpt.isPresent()) {
                    var pastBooking = pastBookingOpt.get();
                    result.put("pastBookingId", pastBooking.getBookingId());
                    if (pastBooking.getSlot() != null) {
                        result.put("pastBookingSlotId", pastBooking.getSlot().getSlotId());
                        result.put("pastBookingStartDateTime", pastBooking.getSlot().getStartDateTime());
                        result.put("pastBookingEndDateTime", pastBooking.getSlot().getEndDateTime());
                        result.put("pastBookingDurationMinutes", pastBooking.getSlot().getDurationMinutes());
                        result.put("pastVenueName", pastBooking.getAllocatedVenueName());
                    } else {
                        if (latestResultOpt.isPresent() && latestResultOpt.get().getAttempt() != null) {
                            result.put("pastBookingStartDateTime", latestResultOpt.get().getAttempt().getSlotStartAt());
                            result.put("pastBookingEndDateTime", latestResultOpt.get().getAttempt().getDeadlineAt());
                        }
                        result.put("pastVenueName", pastBooking.getAllocatedVenueName());
                    }
                    result.put("pastBookingStatus", pastBooking.getStatus().name());
                } else if (latestResultOpt.isPresent() && latestResultOpt.get().getAttempt() != null) {
                    result.put("pastBookingStartDateTime", latestResultOpt.get().getAttempt().getSlotStartAt());
                    result.put("pastBookingEndDateTime", latestResultOpt.get().getAttempt().getDeadlineAt());
                    result.put("pastVenueName", assessment.getVenue());
                }
            } else {
                result.put("isBookingCooldownActive", false);
                result.put("cooldownExpired", true);
                result.put("noticeActive", false);
                result.put("noticeEndsAt", null);
                result.put("noticeRemainingSeconds", 0L);
            }

            // Include existing ACTIVE booking info if assessment is currently BOOKED
            if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.BOOKED && !isCooldownActive) {
                var activeBooking = studentBookingRepository
                        .findActiveBookingsForLevel(student.getUserId(), levelId,
                                List.of(
                                        com.miniprojects.learnandassessportal.model.StudentBooking.BookingStatus.BOOKED,
                                        com.miniprojects.learnandassessportal.model.StudentBooking.BookingStatus.CONFIRMED,
                                        com.miniprojects.learnandassessportal.model.StudentBooking.BookingStatus.CHECKED_IN,
                                        com.miniprojects.learnandassessportal.model.StudentBooking.BookingStatus.IN_PROGRESS))
                        .stream().findFirst();
                if (activeBooking.isPresent()) {
                    var booking = activeBooking.get();
                    if (booking.getSlot() != null) {
                        result.put("bookingSlotId", booking.getSlot().getSlotId());
                        result.put("bookingStartDateTime", booking.getSlot().getStartDateTime());
                        result.put("bookingEndDateTime", booking.getSlot().getEndDateTime());
                        result.put("bookingDurationMinutes", booking.getSlot().getDurationMinutes());
                        result.put("bookingStatus", booking.getStatus().name());
                        result.put("bookingVenueName", booking.getAllocatedVenueName());
                    }
                }
            }
        }

        result.put("eligible", isEligible);
        return ResponseEntity.ok(result);
    }

    /*
     * Removed: POST /api/student/levels/{levelId}/mark-absent (self-service "release my seat").
     *
     * <p>The student launch screen offered "I'm not attending — release my seat", which expired
     * the student's own active bookings and started a 1-day cooldown. Attendance is server-owned:
     * the owning instructor marks PRESENT/ABSENT via PUT /api/assessments/{id}/attendance, and
     * launching additionally requires a PRESENT attendance row on the attempt's booking plus an
     * open booking window. A student-triggered release was therefore never a grant — but it was
     * still a destructive self-service action on a booked seat (releasing after being marked
     * PRESENT, or repeatedly, to churn availability), so the capability is removed at the source
     * rather than only hidden in the UI. No other caller existed.</p>
     */

    // ─── Helpers ─────────────────────────────────────────────────────

    private User resolveStudent(UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (user.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Student role required");
        }
        return user;
    }

    private CourseWithLevelsResponse.LevelSummary toLevelSummary(LevelProgress progress) {
        return CourseWithLevelsResponse.LevelSummary.builder()
                .levelId(progress.getLevel().getLevelId())
                .levelNumber(progress.getLevel().getLevelNumber())
                .title(progress.getLevel().getTitle())
                .description(progress.getLevel().getDescription())
                .levelStatus(progress.getLevelStatus().name())
                .learningStatus(progress.getLearningStatus().name())
                .quizStatus(progress.getQuizStatus().name())
                .assessmentStatus(progress.getAssessmentStatus().name())
                .nextAction(levelProgressionService.determineNextAction(progress))
                .completedAt(progress.getCompletedAt())
                .build();
    }
}
