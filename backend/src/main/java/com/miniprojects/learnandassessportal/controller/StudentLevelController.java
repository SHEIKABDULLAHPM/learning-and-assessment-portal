package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.CourseWithLevelsResponse;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseEnrollment;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.LevelProgress;
import com.miniprojects.learnandassessportal.model.Lesson;
import com.miniprojects.learnandassessportal.model.LessonProgress;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.model.Quiz;
import com.miniprojects.learnandassessportal.model.QuizAttempt;
import com.miniprojects.learnandassessportal.model.QuizAttemptQuestion;
import com.miniprojects.learnandassessportal.model.Question;
import com.miniprojects.learnandassessportal.model.ReattemptRequest;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.LessonProgressRepository;
import com.miniprojects.learnandassessportal.repository.LessonRepository;
import com.miniprojects.learnandassessportal.repository.LevelProgressRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptQuestionRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.ReattemptRequestRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.LevelProgressionService;
import com.miniprojects.learnandassessportal.service.QuizService;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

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
    private final CourseLevelRepository courseLevelRepository;
    private final LevelProgressRepository levelProgressRepository;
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
    private final UserRepository userRepository;
    private final AuthorizationPolicyService authorizationPolicyService;
    private final ReattemptRequestRepository reattemptRequestRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final QuizService quizService;
    private final QuizAttemptQuestionRepository quizAttemptQuestionRepository;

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
                List<LevelProgress> progressList = levelProgressionService.getStudentCourseProgress(student.getUserId(), course.getCourseId());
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
            List<CourseLevel> levels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(course.getCourseId());
            int totalLevels = levels.size();
            List<LevelProgress> progressList = levelProgressionService.getStudentCourseProgress(student.getUserId(), course.getCourseId());

            long completedCount = progressList.stream()
                    .filter(p -> p.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED)
                    .count();

            Optional<LevelProgress> current = progressList.stream()
                    .filter(p -> p.getLevelStatus() != LevelProgress.LevelOverallStatus.COMPLETED
                            && p.getLevelStatus() != LevelProgress.LevelOverallStatus.LOCKED)
                    .findFirst();

            String enrollmentStatus = enrollment.getCompleted() ? "COMPLETED" : "IN_PROGRESS";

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
        authorizationPolicyService.assertCourseAccess(courseId, userDetails.getUsername());

        Map<String, Object> dashboard = levelProgressionService.getCourseDashboard(student.getUserId(), courseId);
        return ResponseEntity.ok(dashboard);
    }

    // ─── Level Dashboard ─────────────────────────────────────────────

    /**
     * GET /api/student/levels/{levelId}/dashboard
     * Get the detailed dashboard for a specific level.
     */
    @GetMapping("/levels/{levelId}/dashboard")
    public ResponseEntity<Map<String, Object>> getLevelDashboard(
            @PathVariable Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        Map<String, Object> dashboard = levelProgressionService.getLevelDashboard(student.getUserId(), levelId);
        return ResponseEntity.ok(dashboard);
    }

    // ─── Learning Content ────────────────────────────────────────────

    /**
     * GET /api/student/levels/{levelId}/learning
     * Get learning content (modules/lessons) for a level.
     */
    @GetMapping("/levels/{levelId}/learning")
    public ResponseEntity<Map<String, Object>> getLevelLearning(
            @PathVariable Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        // CRITICAL: Block access to learning content for locked levels
        levelProgressionService.assertLevelContentAccessible(student.getUserId(), levelId);
        LevelProgress progress = levelProgressionService.getStudentLevelProgress(student.getUserId(), levelId);

        // Get the module linked to this level
        CourseLevel level = progress.getLevel();
        com.miniprojects.learnandassessportal.model.Module module = moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(level.getCourse().getCourseId())
                .stream()
                .filter(m -> m.getLevel() != null && m.getLevel().getLevelId().equals(levelId))
                .findFirst()
                .orElse(null);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("levelId", levelId);
        result.put("learningStatus", progress.getLearningStatus().name());

        if (module != null) {
            List<Lesson> lessons = lessonRepository.findByModule_ModuleIdOrderByLessonOrderAsc(module.getModuleId());
            List<Map<String, Object>> lessonDetails = new ArrayList<>();
            for (Lesson lesson : lessons) {
                boolean completed = lessonProgressRepository
                        .existsByStudent_UserIdAndLesson_LessonId(student.getUserId(), lesson.getLessonId());
                Map<String, Object> lessonInfo = new LinkedHashMap<>();
                lessonInfo.put("lessonId", lesson.getLessonId());
                lessonInfo.put("title", lesson.getTitle());
                lessonInfo.put("contentType", lesson.getContentType() != null ? lesson.getContentType().name() : null);
                lessonInfo.put("completed", completed);
                lessonInfo.put("lessonOrder", lesson.getLessonOrder());
                lessonDetails.add(lessonInfo);
            }
            result.put("moduleId", module.getModuleId());
            result.put("lessons", lessonDetails);
            result.put("totalLessons", lessons.size());
            long completedLessons = lessonDetails.stream().filter(l -> Boolean.TRUE.equals(l.get("completed"))).count();
            result.put("completedLessons", completedLessons);
        } else {
            result.put("lessons", List.of());
            result.put("totalLessons", 0);
            result.put("completedLessons", 0);
        }

        return ResponseEntity.ok(result);
    }

    /**
     * POST /api/student/levels/{levelId}/learning/complete
     * Mark learning as completed for a level.
     */
    @PostMapping("/levels/{levelId}/learning/complete")
    public ResponseEntity<Map<String, Object>> completeLevelLearning(
            @PathVariable Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        LevelProgress progress = levelProgressionService.completeLearning(student.getUserId(), levelId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("learningStatus", progress.getLearningStatus().name());
        result.put("quizStatus", progress.getQuizStatus().name());
        result.put("levelStatus", progress.getLevelStatus().name());
        result.put("message", "Learning completed. Quiz is now available.");
        return ResponseEntity.ok(result);
    }

    // ─── Level Quiz ──────────────────────────────────────────────────

    /**
     * GET /api/student/levels/{levelId}/quiz
     * Get quiz for a level (checks learning completion first).
     */
    @GetMapping("/levels/{levelId}/quiz")
    public ResponseEntity<Map<String, Object>> getLevelQuiz(
            @PathVariable Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        // CRITICAL: Block access to quiz content for locked levels
        levelProgressionService.assertLevelContentAccessible(student.getUserId(), levelId);
        LevelProgress progress = levelProgressionService.getStudentLevelProgress(student.getUserId(), levelId);

        if (progress.getLearningStatus() != LevelProgress.LearningStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Complete the required learning content to unlock the quiz.");
        }

        CourseLevel level = progress.getLevel();
        // Find the module linked to this level
        com.miniprojects.learnandassessportal.model.Module linkedModule = moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(level.getCourse().getCourseId())
                .stream()
                .filter(m -> m.getLevel() != null && m.getLevel().getLevelId().equals(levelId))
                .findFirst().orElse(null);

        // Find quiz: first by level, then by module
        List<Quiz> quizzes = quizRepository.findByLevel_LevelId(levelId);
        if (quizzes.isEmpty() && linkedModule != null) {
            quizzes = quizRepository.findByModule_ModuleId(linkedModule.getModuleId());
        }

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
            result.put("questionsPerAttempt", quiz.getQuestionsPerAttempt());
            result.put("poolSize", quiz.getQuestions() == null ? 0 : quiz.getQuestions().size());

            // Server-authoritative per-attempt delivery: draw/persist a random subset
            // (Questions-Per-Attempt) for this student's in-progress attempt. Re-entry
            // returns the SAME frozen subset; scoring later uses exactly these questions.
            QuizAttempt attempt = quizService.beginLevelQuizAttempt(quiz.getQuizId(), student.getUserId());
            result.put("attemptId", attempt.getAttemptId());
            result.put("durationMinutes", quiz.getDurationMinutes());
            result.put("startedAt", attempt.getStartedAt());
            result.put("deadlineAt", attempt.getDeadlineAt());
            result.put("submitted", attempt.getSubmittedAt() != null);

            // Draw count = number of questions served for this attempt (frozen subset).
            List<QuizAttemptQuestion> drawn = quizService.getAttemptQuestions(attempt.getAttemptId());
            result.put("questionCount", drawn == null ? 0 : drawn.size());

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

        // Resolve the quiz for this level server-side (do not trust the client's IDs).
        CourseLevel level = levelProgressionService.getStudentLevelProgress(student.getUserId(), levelId).getLevel();
        Module linkedModule = moduleRepository
                .findByCourse_CourseIdOrderByModuleOrderAsc(level.getCourse().getCourseId())
                .stream()
                .filter(m -> m.getLevel() != null && m.getLevel().getLevelId().equals(levelId))
                .findFirst().orElse(null);
        List<Quiz> quizzes = quizRepository.findByLevel_LevelId(levelId);
        if (quizzes.isEmpty() && linkedModule != null) {
            quizzes = quizRepository.findByModule_ModuleId(linkedModule.getModuleId());
        }
        if (quizzes.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No quiz configured for this level");
        }
        Long quizId = quizzes.get(0).getQuizId();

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

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("levelId", levelId);
        result.put("assessmentStatus", progress.getAssessmentStatus().name());
        result.put("eligible", progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.ELIGIBLE
                || progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.BOOKING_REQUIRED);
        result.put("quizPassed", progress.getQuizStatus() == LevelProgress.QuizStatus.PASSED);
        result.put("learningCompleted", progress.getLearningStatus() == LevelProgress.LearningStatus.COMPLETED);

        // Find assessment for this level
        Assessment assessment = assessmentRepository.findFirstByLevel_LevelIdOrderByCreatedAtDesc(levelId).orElse(null);
        if (assessment != null) {
            result.put("assessmentId", assessment.getAssessmentId());
            result.put("title", assessment.getTitle());
            result.put("description", assessment.getDescription());
            result.put("durationMinutes", assessment.getDurationMinutes());
            result.put("scheduledAt", assessment.getScheduledAt());

            // Attempt info
            long attemptsUsed = assessmentAttemptRepository
                    .countByAssessment_AssessmentIdAndStudent_UserId(assessment.getAssessmentId(), student.getUserId());
            result.put("attemptsUsed", attemptsUsed);
            if (progress.getLevel().getAttemptLimit() != null) {
                result.put("attemptLimit", progress.getLevel().getAttemptLimit());
                result.put("attemptsRemaining", progress.getLevel().getAttemptLimit() - attemptsUsed);
            }

            // Check for pending reattempt request
            boolean hasPendingRequest = reattemptRequestRepository
                    .existsByStudent_UserIdAndLevel_LevelIdAndStatus(student.getUserId(), levelId, ReattemptRequest.RequestStatus.PENDING);
            result.put("hasPendingReattemptRequest", hasPendingRequest);
            result.put("requiresApproval", progress.getLevel().getRequiresApproval());

            // Include existing booking info if assessment is booked.
            // Search the student's active booking across all of this level's assessments
            // (a level can hold multiple assessments) so the display reflects whatever the
            // student actually booked, even if the current "first" assessment differs.
            if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.BOOKED) {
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

        return ResponseEntity.ok(result);
    }

    // ─── Reattempt Requests ──────────────────────────────────────────

    /**
     * POST /api/student/levels/{levelId}/reattempt-request
     * Submit a reattempt request for a failed assessment.
     */
    @PostMapping("/levels/{levelId}/reattempt-request")
    public ResponseEntity<Map<String, Object>> submitReattemptRequest(
            @PathVariable Long levelId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        // CRITICAL: Validate eligibility before allowing reattempt request
        levelProgressionService.assertLevelContentAccessible(student.getUserId(), levelId);
        String reason = body.get("reason");
        if (reason == null || reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reason is required");
        }

        ReattemptRequest request = levelProgressionService.createReattemptRequest(student.getUserId(), levelId, reason);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("requestId", request.getRequestId());
        result.put("status", request.getStatus().name());
        result.put("message", "Reattempt request submitted. Awaiting instructor approval.");
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    /**
     * GET /api/student/my-reattempt-requests
     * Get student's reattempt request history.
     */
    @GetMapping("/my-reattempt-requests")
    public ResponseEntity<List<ReattemptRequest>> getMyReattemptRequests(
            @RequestParam(required = false) Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        List<ReattemptRequest> requests;
        if (courseId != null) {
            requests = reattemptRequestRepository.findByStudent_UserIdAndCourse_CourseIdOrderByCreatedAtDesc(student.getUserId(), courseId);
        } else {
            requests = courseEnrollmentRepository.findByStudent_UserId(student.getUserId()).stream()
                    .flatMap(e -> reattemptRequestRepository.findByStudent_UserIdAndCourse_CourseIdOrderByCreatedAtDesc(student.getUserId(), e.getCourse().getCourseId()).stream())
                    .collect(Collectors.toList());
        }
        return ResponseEntity.ok(requests);
    }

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
                .completedAt(progress.getCompletedAt())
                .build();
    }
}
