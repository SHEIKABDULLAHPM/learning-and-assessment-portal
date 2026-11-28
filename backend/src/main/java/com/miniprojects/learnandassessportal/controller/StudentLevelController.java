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
                    .map(progress -> {
                        if (progress.getAssessmentStatus() == LevelProgress.AssessmentStatus.BOOKED) {
                            LevelProgress reconciled = levelProgressionService.reconcileBookedAssessmentStatus(student.getUserId(), progress.getLevel().getLevelId());
                            return reconciled != null ? reconciled : progress;
                        }
                        return progress;
                    })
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
     *
     * <p>Read-only (STU-A08). Opening the page no longer creates, closes or re-draws an
     * attempt: it reports the attempt the student may resume (frozen subset + server
     * deadline) or a start-screen shape when there is none. Creation stays on the write
     * paths — {@code POST …/quiz/start} for a first attempt and {@code POST …/quiz/reattempt}
     * for a retake — so a page fetch can never mutate exam state.</p>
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
        com.miniprojects.learnandassessportal.model.Module linkedModule = findLinkedModuleForLevel(level);
        List<Quiz> quizzes = findPublishedQuizzesForLevel(levelId, linkedModule);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("levelId", levelId);
        if (level.getCourse() != null) {
            result.put("courseId", level.getCourse().getCourseId());
            result.put("courseTitle", level.getCourse().getTitle());
        }
        result.put("levelNumber", level.getLevelNumber());
        result.put("levelTitle", level.getTitle());
        result.put("quizStatus", progress.getQuizStatus().name());
        result.put("quizPassPercent", level.getQuizPassPercent());
        result.put("hasQuiz", !quizzes.isEmpty());
        if (linkedModule != null) {
            result.put("moduleId", linkedModule.getModuleId());
        }

        if (!quizzes.isEmpty()) {
            Quiz quiz = quizzes.get(0);
            result.put("quizId", quiz.getQuizId());
            result.put("encryptedId", com.miniprojects.learnandassessportal.security.UrlEncryptionService.encryptQuizStatic(quiz.getQuizId()));
            result.put("encryptedQuizId", com.miniprojects.learnandassessportal.security.UrlEncryptionService.encryptQuizStatic(quiz.getQuizId()));
            result.put("quizTitle", quiz.getTitle());
            result.put("quizDescription", quiz.getDescription());

            int poolSize = quiz.getQuestions() == null ? 0 : quiz.getQuestions().size();
            // The draw this quiz would serve, computed without creating anything.
            int plannedDrawCount = quizService.resolvePlannedDrawCount(quiz);
            QuizAttempt attempt = quizService.findLevelQuizAttempt(quiz.getQuizId(), student.getUserId());

            result.put("durationMinutes", quiz.getDurationMinutes());
            result.put("totalMarks", plannedDrawCount
                    * (quiz.getMarksPerQuestion() != null ? quiz.getMarksPerQuestion() : 1));
            result.put("poolSize", poolSize);
            result.put("questionsPerAttempt", plannedDrawCount);

            List<Map<String, Object>> questionList = new ArrayList<>();
            if (attempt != null) {
                result.put("attemptId", attempt.getAttemptId());
                result.put("startedAt", attempt.getStartedAt());
                result.put("deadlineAt", attempt.getDeadlineAt());
                result.put("submitted", attempt.getSubmittedAt() != null);
                result.put("totalMarks", attempt.getTotalMarks());

                // Draw count = number of questions served for this attempt (frozen subset).
                List<QuizAttemptQuestion> drawn = quizService.getAttemptQuestions(attempt.getAttemptId());
                int drawnCount = drawn == null ? 0 : drawn.size();
                result.put("questionCount", drawnCount);

                // Return sanitized questions (no correctAnswer) for the student.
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
            } else {
                // Nothing to resume: no attempt is created here, and the start screen
                // still needs the shape it renders (no attempt id, no timer, honest count).
                result.put("attemptId", null);
                result.put("startedAt", null);
                result.put("deadlineAt", null);
                result.put("submitted", false);
                result.put("questionCount", plannedDrawCount);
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
     * GET /api/student/quiz/{quizId}
     *
     * Retrieves the quiz details and active attempt using the OpenSSL-compatible
     * encrypted quiz identifier (or numeric quiz ID for backwards compatibility).
     */
    @GetMapping("/quiz/{quizId}")
    public ResponseEntity<Map<String, Object>> getQuizById(
            @PathVariable Long quizId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found"));
        if (quiz.getLevel() != null) {
            return getLevelQuiz(quiz.getLevel().getLevelId(), userDetails);
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quiz is not attached to a level");
    }

    @PostMapping("/quiz/{quizId}/start")
    public ResponseEntity<Map<String, Object>> startQuizById(
            @PathVariable Long quizId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found"));
        if (quiz.getLevel() != null) {
            return startLevelQuiz(quiz.getLevel().getLevelId(), userDetails);
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quiz is not attached to a level");
    }

    @PostMapping("/quiz/{quizId}/answer")
    public ResponseEntity<Map<String, Object>> autosaveQuizAnswerById(
            @PathVariable Long quizId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found"));
        if (quiz.getLevel() != null) {
            return autosaveLevelQuizAnswer(quiz.getLevel().getLevelId(), body, userDetails);
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quiz is not attached to a level");
    }

    @PostMapping("/quiz/{quizId}/submit")
    public ResponseEntity<Map<String, Object>> submitQuizById(
            @PathVariable Long quizId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found"));
        if (quiz.getLevel() != null) {
            return submitLevelQuiz(quiz.getLevel().getLevelId(), body, userDetails);
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quiz is not attached to a level");
    }

    @PostMapping("/quiz/{quizId}/evaluate")
    public ResponseEntity<Map<String, Object>> evaluateQuizById(
            @PathVariable Long quizId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found"));
        if (quiz.getLevel() != null) {
            return evaluateLevelQuiz(quiz.getLevel().getLevelId(), body, userDetails);
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quiz is not attached to a level");
    }

    @PostMapping("/quiz/{quizId}/reattempt")
    public ResponseEntity<Map<String, Object>> retakeQuizById(
            @PathVariable Long quizId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found"));
        if (quiz.getLevel() != null) {
            return retakeLevelQuiz(quiz.getLevel().getLevelId(), userDetails);
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quiz is not attached to a level");
    }

    /**
     * POST /api/student/levels/{levelId}/quiz/reattempt
     *
     * Creates the retake attempt after a previous one has been submitted (STU-A08).
     * Previously the Retake button asked the READ endpoint for {@code ?reattempt=true},
     * which made a page fetch responsible for closing and re-creating attempts. The
     * destructive half now lives on this explicit POST only, so the client still retakes
     * in one click but the GET stays side-effect free.
     *
     * <p>The attempt is created unstarted: the countdown is minted by the Start click
     * (STU-017), so choosing to retake never consumes exam time. The STU-A02 guard still
     * applies — a LIVE attempt is refused with 409 rather than being discarded.</p>
     */
    @PostMapping("/levels/{levelId}/quiz/reattempt")
    public ResponseEntity<Map<String, Object>> retakeLevelQuiz(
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
        QuizAttempt attempt = quizService.beginLevelQuizAttempt(
                quizzes.get(0).getQuizId(), student.getUserId(), true);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("attemptId", attempt.getAttemptId());
        body.put("startedAt", attempt.getStartedAt());
        body.put("deadlineAt", attempt.getDeadlineAt());
        body.put("submitted", attempt.getSubmittedAt() != null);
        return ResponseEntity.ok(body);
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
     * POST /api/student/levels/{levelId}/quiz/answer
     *
     * Autosaves ONE answer for an in-progress level-quiz attempt (STU-A07). The server
     * keeps its own copy so a submission arriving after the deadline can still be graded
     * on the work the student actually did, while a client that suppresses its countdown
     * gains nothing: past the deadline + grace the submit path ignores the payload and
     * scores only these persisted answers.
     *
     * Best-effort by design — a failed save must never block answering the next question;
     * the browser-side draft remains the offline fallback.
     */
    @PostMapping("/levels/{levelId}/quiz/answer")
    public ResponseEntity<Map<String, Object>> autosaveLevelQuizAnswer(
            @PathVariable Long levelId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        User student = resolveStudent(userDetails);
        levelProgressionService.assertLevelContentAccessible(student.getUserId(), levelId);

        Long attemptId = parseLongField(body, "attemptId");
        if (attemptId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "attemptId is required");
        }
        Long questionId = parseLongField(body, "questionId");
        if (questionId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "questionId is required");
        }
        Object rawAnswer = body.get("answer");

        // The quiz is derived from the attempt server-side; a client-supplied quizId is never
        // trusted. The service re-checks ownership, state and the deadline.
        QuizAttempt attempt = quizAttemptRepository.findById(attemptId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found"));
        QuizAttempt saved = quizService.saveAttemptAnswer(
                attemptId, attempt.getQuiz().getQuizId(), student.getUserId(), questionId,
                rawAnswer == null ? null : rawAnswer.toString());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("saved", true);
        out.put("attemptId", attemptId);
        out.put("questionId", questionId);
        out.put("deadlineAt", saved.getDeadlineAt());
        return ResponseEntity.ok(out);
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

        Long attemptId = parseLongField(body, "attemptId");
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

    private static Long parseLongField(Map<String, Object> body, String field) {
        Object val = body == null ? null : body.get(field);
        if (val == null) return null;
        if (val instanceof Number n) return n.longValue();
        try {
            String s = val.toString().trim();
            return s.isEmpty() ? null : Long.parseLong(s);
        } catch (NumberFormatException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must be a valid integer");
        }
    }

    private static Double parseDoubleField(Map<String, Object> body, String field) {
        Object val = body == null ? null : body.get(field);
        if (val == null) return null;
        if (val instanceof Number n) {
            double d = n.doubleValue();
            if (!Double.isFinite(d)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must be a finite number");
            }
            return d;
        }
        try {
            String s = val.toString().trim();
            if (s.isEmpty()) return null;
            double d = Double.parseDouble(s);
            if (!Double.isFinite(d)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must be a finite number");
            }
            return d;
        } catch (NumberFormatException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must be a valid number");
        }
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
        Double percentage = parseDoubleField(body, "percentage");
        Long quizId = parseLongField(body, "quizId");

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
            result.put("encryptedId", com.miniprojects.learnandassessportal.security.UrlEncryptionService.encryptAssessmentStatic(assessment.getAssessmentId()));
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

            // Always-present, backend-authored copy for the 12-hour rebooking cooldown.
            result.putAll(bookingNoticeService.noticeCopy(LevelProgressionService.REBOOKING_COOLDOWN_HOURS));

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

            boolean hasAttended = "FAILED".equals(cooldownReason) || latestResultOpt.isPresent();
            result.put("hasAttendedPreviousAssessment", hasAttended);

            if (latestResultOpt.isPresent()) {
                AssessmentResult lr = latestResultOpt.get();
                double passThreshold = assessment.getPassMarks() != null ? assessment.getPassMarks() : 50.0;
                boolean passed = lr.getFinalStatus() == AssessmentResult.FinalStatus.CLEARED
                        || (lr.getPercentage() != null && lr.getPercentage() >= passThreshold);
                result.put("latestResultPassed", passed);
                LocalDateTime ref = levelProgressionService.resolveSlotStartReference(lr);
                if (ref != null) {
                    LocalDateTime attendedEnd = ref.plusHours(LevelProgressionService.REBOOKING_COOLDOWN_HOURS);
                    if (istNow.isBefore(attendedEnd)) {
                        result.put("attendedCooldownActive", true);
                        result.put("attendedEndsAt", attendedEnd.toString());
                        result.put("attendedRemainingSeconds", bookingNoticeService.remainingSeconds(istNow, attendedEnd));
                    }
                }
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
        Long levelId = progress.getLevel().getLevelId();
        boolean hasQuiz = levelProgressionService.levelHasPublishedQuiz(levelId);
        Long quizId = null;
        String encryptedQuizId = null;
        if (hasQuiz) {
            List<Quiz> quizzes = quizRepository.findByLevel_LevelId(levelId).stream()
                    .filter(q -> Boolean.TRUE.equals(q.getPublished()))
                    .toList();
            if (!quizzes.isEmpty()) {
                quizId = quizzes.get(0).getQuizId();
                encryptedQuizId = com.miniprojects.learnandassessportal.security.UrlEncryptionService.encryptQuizStatic(quizId);
            }
        }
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
                .quizId(quizId)
                .encryptedQuizId(encryptedQuizId)
                .hasQuiz(hasQuiz)
                .totalAttemptCount(progress.getTotalAttemptCount() != null ? progress.getTotalAttemptCount() : 0)
                .currentCycleAttemptCount(progress.getCurrentCycleAttemptCount() != null ? progress.getCurrentCycleAttemptCount() : 0)
                .attemptCount(progress.getTotalAttemptCount() != null ? progress.getTotalAttemptCount() : 0)
                .build();
    }
}
