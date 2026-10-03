package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.service.AuditLogService;
import com.miniprojects.learnandassessportal.service.LevelProgressionService;
import com.miniprojects.learnandassessportal.service.QuizService;
import com.miniprojects.learnandassessportal.service.QuizUploadService;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/**
 * Instructor API for level-wise course management.
 * Instructors can view student progress, review reattempt requests, and manage levels
 * for courses they own.
 */
@RestController
@RequestMapping("/api/instructor/levels")
@RequiredArgsConstructor
public class InstructorLevelController {

    private final LevelProgressionService levelProgressionService;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final AuthorizationPolicyService authorizationPolicyService;
    private final AuditLogService auditLogService;
    private final QuizService quizService;
    private final QuizUploadService quizUploadService;

    // ─── Level Management ────────────────────────────────────────────

    @PostMapping("/courses/{courseId}")
    public ResponseEntity<CourseLevel> createLevel(
            @PathVariable Integer courseId,
            @RequestBody CourseLevel level,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        authorizationPolicyService.assertCourseOwner(courseId, userDetails.getUsername());

        CourseLevel created = levelProgressionService.createLevel(courseId, level);
        auditLogService.logEvent(userDetails.getUsername(), "INSTRUCTOR", "COURSE_LEVEL",
                String.valueOf(created.getLevelId()), "CREATED",
                Map.of("courseId", courseId, "levelNumber", created.getLevelNumber()), null, null, null,
                "Instructor created level " + created.getLevelNumber() + ": " + created.getTitle());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/courses/{courseId}")
    public ResponseEntity<List<CourseLevel>> getCourseLevels(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        authorizationPolicyService.assertCourseOwner(courseId, userDetails.getUsername());
        return ResponseEntity.ok(levelProgressionService.getLevelsForCourse(courseId));
    }

    @PutMapping("/{levelId}")
    public ResponseEntity<CourseLevel> updateLevel(
            @PathVariable Long levelId,
            @RequestBody CourseLevel updatedData,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        CourseLevel level = levelProgressionService.getLevelById(levelId);
        authorizationPolicyService.assertCourseOwner(level.getCourse().getCourseId(), userDetails.getUsername());
        return ResponseEntity.ok(levelProgressionService.updateLevel(levelId, updatedData));
    }

    @PutMapping("/{levelId}/status")
    public ResponseEntity<CourseLevel> updateLevelStatus(
            @PathVariable Long levelId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        CourseLevel level = levelProgressionService.getLevelById(levelId);
        authorizationPolicyService.assertCourseOwner(level.getCourse().getCourseId(), userDetails.getUsername());
        String statusStr = body.get("status");
        if (statusStr == null || statusStr.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A 'status' value is required");
        }
        CourseLevel.LevelStatus status;
        try {
            status = CourseLevel.LevelStatus.valueOf(statusStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status: " + statusStr);
        }
        return ResponseEntity.ok(levelProgressionService.updateLevelStatus(levelId, status));
    }

    @DeleteMapping("/{levelId}")
    public ResponseEntity<?> deleteLevel(
            @PathVariable Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        CourseLevel level = levelProgressionService.getLevelById(levelId);
        authorizationPolicyService.assertCourseOwner(level.getCourse().getCourseId(), userDetails.getUsername());
        levelProgressionService.deleteLevel(levelId);
        return ResponseEntity.ok(Map.of("message", "Level deleted successfully"));
    }

    // ─── Student Progress ────────────────────────────────────────────

    @GetMapping("/courses/{courseId}/student-progress")
    public ResponseEntity<List<Map<String, Object>>> getStudentProgress(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        authorizationPolicyService.assertCourseOwner(courseId, userDetails.getUsername());

        List<CourseEnrollment> enrollments = courseEnrollmentRepository.findByCourse_CourseId(courseId);
        List<Map<String, Object>> result = new ArrayList<>();

        for (CourseEnrollment enrollment : enrollments) {
            Integer studentId = enrollment.getStudent().getUserId();
            List<LevelProgress> progressList = levelProgressionService.getStudentCourseProgress(studentId, courseId);

            long completedLevels = progressList.stream()
                    .filter(p -> p.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED)
                    .count();

            Map<String, Object> studentInfo = new LinkedHashMap<>();
            studentInfo.put("studentId", studentId);
            studentInfo.put("studentName", enrollment.getStudent().getFullName());
            studentInfo.put("studentEmail", enrollment.getStudent().getEmail());
            studentInfo.put("enrolledAt", enrollment.getEnrolledAt());
            studentInfo.put("completedLevels", completedLevels);
            studentInfo.put("totalLevels", progressList.size());
            studentInfo.put("progressPercent", progressList.size() > 0
                    ? (int) Math.round((double) completedLevels / progressList.size() * 100) : 0);

            // Current level info
            Optional<LevelProgress> current = progressList.stream()
                    .filter(p -> p.getLevelStatus() != LevelProgress.LevelOverallStatus.COMPLETED
                            && p.getLevelStatus() != LevelProgress.LevelOverallStatus.LOCKED)
                    .findFirst();
            current.ifPresent(cp -> {
                studentInfo.put("currentLevel", cp.getLevel().getLevelNumber());
                studentInfo.put("currentLevelTitle", cp.getLevel().getTitle());
                studentInfo.put("currentLevelStatus", cp.getLevelStatus().name());
            });

            // Per-level details
            List<Map<String, Object>> levels = new ArrayList<>();
            for (LevelProgress p : progressList) {
                Map<String, Object> levelDetail = new LinkedHashMap<>();
                levelDetail.put("levelId", p.getLevel().getLevelId());
                levelDetail.put("levelNumber", p.getLevel().getLevelNumber());
                levelDetail.put("title", p.getLevel().getTitle());
                levelDetail.put("levelStatus", p.getLevelStatus().name());
                levelDetail.put("learningStatus", p.getLearningStatus().name());
                levelDetail.put("quizStatus", p.getQuizStatus().name());
                levelDetail.put("assessmentStatus", p.getAssessmentStatus().name());
                levels.add(levelDetail);
            }
            studentInfo.put("levels", levels);
            result.add(studentInfo);
        }

        return ResponseEntity.ok(result);
    }

    // ─── Level Quiz (Overall Quiz per course level) ───────────────────

    /**
     * GET /api/instructor/levels/{levelId}/quiz
     * List all quizzes owned by the level (instructor/admin management view).
     */
    @GetMapping("/{levelId}/quiz")
    public ResponseEntity<List<Quiz>> getLevelQuizzes(
            @PathVariable Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        List<Quiz> quizzes = quizService.getQuizzesByLevel(levelId, userDetails.getUsername());
        return ResponseEntity.ok(quizzes);
    }

    /**
     * POST /api/instructor/levels/{levelId}/quiz
     * Create an Overall Quiz bound to the level (module = null).
     */
    @PostMapping("/{levelId}/quiz")
    public ResponseEntity<Quiz> saveLevelQuiz(
            @PathVariable Long levelId,
            @RequestBody Quiz quiz,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        Quiz saved = quizService.saveLevelQuiz(levelId, quiz, userDetails.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    /**
     * POST /api/instructor/levels/{levelId}/quiz/upload
     * Bulk upload level-quiz questions from a CSV file (mirrors the module upload).
     */
    @PostMapping("/{levelId}/quiz/upload")
    public ResponseEntity<?> uploadLevelQuizFile(
            @PathVariable Long levelId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "title", defaultValue = "Overall Quiz") String title,
            @RequestParam(value = "description", defaultValue = "Uploaded Quiz") String description,
            @RequestParam(value = "questionsPerAttempt", required = false) Integer questionsPerAttempt,
            @RequestParam(value = "durationMinutes", required = false) Integer durationMinutes,
            @RequestParam(value = "published", required = false) Boolean published,
            @RequestParam(value = "marksPerQuestion", required = false) Integer marksPerQuestion,
            @RequestParam(value = "passingPercentage", required = false) Double passingPercentage,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        try {
            List<Question> questions = quizUploadService.processUploadedFile(file);

            Quiz quiz = new Quiz();
            quiz.setTitle(title);
            quiz.setDescription(description);
            quiz.setQuestions(questions);
            if (questionsPerAttempt != null && questionsPerAttempt > 0) {
                quiz.setQuestionsPerAttempt(Math.min(questionsPerAttempt, questions.size()));
            }
            if (durationMinutes != null && durationMinutes > 0) {
                quiz.setDurationMinutes(durationMinutes);
            }
            if (published != null) {
                quiz.setPublished(published);
            }
            if (marksPerQuestion != null && marksPerQuestion > 0) {
                quiz.setMarksPerQuestion(marksPerQuestion);
            }
            if (passingPercentage != null && passingPercentage >= 0 && passingPercentage <= 100) {
                quiz.setPassingPercentage(passingPercentage);
            }

            Quiz savedQuiz = quizService.saveLevelQuiz(levelId, quiz, userDetails.getUsername());

            return ResponseEntity.ok(Map.of(
                    "quiz", savedQuiz,
                    "questionsCount", questions.size(),
                    "message", "Successfully uploaded " + questions.size() + " questions."));
        } catch (ResponseStatusException e) {
            throw e;
        } catch (org.springframework.security.access.AccessDeniedException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                    "error", e.getMessage() != null ? e.getMessage() : "Failed to process the uploaded file"));
        }
    }

    /**
     * POST /api/instructor/levels/{levelId}/quiz/upload/preview
     * Preview parsed questions from a CSV file without saving.
     */
    @PostMapping("/{levelId}/quiz/upload/preview")
    public ResponseEntity<?> previewLevelQuizUpload(
            @PathVariable Long levelId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        try {
            authorizationPolicyService.assertLevelOwner(levelId, userDetails.getUsername());
            List<Question> questions = quizUploadService.processUploadedFile(file);
            return ResponseEntity.ok(Map.of(
                    "questions", questions,
                    "questionsCount", questions.size()));
        } catch (ResponseStatusException e) {
            throw e;
        } catch (org.springframework.security.access.AccessDeniedException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                    "error", e.getMessage() != null ? e.getMessage() : "Failed to process the uploaded file"));
        }
    }

    /**
     * PUT /api/instructor/levels/{levelId}/quiz/{quizId}
     * Update a level quiz's settings (title, description, QPA, duration, publish,
     * marks, passing %). Fields are applied selectively (non-null only).
     */
    @PutMapping("/{levelId}/quiz/{quizId}")
    public ResponseEntity<Quiz> updateLevelQuizSettings(
            @PathVariable Long levelId,
            @PathVariable Long quizId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Boolean published = body.get("published") != null
                ? Boolean.valueOf(body.get("published").toString())
                : null;
        Integer marksPerQuestion = body.get("marksPerQuestion") != null
                ? ((Number) body.get("marksPerQuestion")).intValue()
                : null;
        Double passingPercentage = body.get("passingPercentage") != null
                ? ((Number) body.get("passingPercentage")).doubleValue()
                : null;

        Quiz updated = quizService.updateLevelQuizSettings(
                levelId,
                quizId,
                body.get("title") != null ? body.get("title").toString() : null,
                body.get("description") != null ? body.get("description").toString() : null,
                body.get("questionsPerAttempt") != null
                        ? ((Number) body.get("questionsPerAttempt")).intValue()
                        : null,
                body.get("durationMinutes") != null
                        ? ((Number) body.get("durationMinutes")).intValue()
                        : null,
                published,
                marksPerQuestion,
                passingPercentage,
                userDetails.getUsername());
        return ResponseEntity.ok(updated);
    }

    @PatchMapping("/{levelId}/quiz/{quizId}/publish")
    public ResponseEntity<Quiz> toggleLevelQuizPublish(
            @PathVariable Long levelId,
            @PathVariable Long quizId,
            @RequestParam boolean published,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Quiz updated = quizService.toggleLevelQuizPublish(levelId, quizId, published, userDetails.getUsername());
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{levelId}/quiz/{quizId}")
    public ResponseEntity<Void> deleteLevelQuiz(
            @PathVariable Long levelId,
            @PathVariable Long quizId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        quizService.deleteLevelQuiz(levelId, quizId, userDetails.getUsername());
        return ResponseEntity.noContent().build();
    }

    // ─── Level Quiz Question CRUD ───────────────────────────────────────
    // Individual question management (add / edit / delete one question at a
    // time) for the level's OVERALL QUIZ.

    /**
     * POST /api/instructor/levels/{levelId}/quiz/{quizId}/questions
     * Add a single question to an overall quiz managed by this level.
     */
    @PostMapping("/{levelId}/quiz/{quizId}/questions")
    public ResponseEntity<Question> addLevelQuizQuestion(
            @PathVariable Long levelId,
            @PathVariable Long quizId,
            @RequestBody Question request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Question saved = quizService.addLevelQuizQuestion(levelId, quizId, request, userDetails.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    /**
     * PUT /api/instructor/levels/{levelId}/quiz/{quizId}/questions/{questionId}
     * Update a single question of the level's overall quiz.
     */
    @PutMapping("/{levelId}/quiz/{quizId}/questions/{questionId}")
    public ResponseEntity<Question> updateLevelQuizQuestion(
            @PathVariable Long levelId,
            @PathVariable Long quizId,
            @PathVariable Long questionId,
            @RequestBody Question request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Question updated = quizService.updateLevelQuizQuestion(levelId, quizId, questionId, request, userDetails.getUsername());
        return ResponseEntity.ok(updated);
    }

    /**
     * DELETE /api/instructor/levels/{levelId}/quiz/{quizId}/questions/{questionId}
     * Remove a single question from the level's overall quiz.
     */
    @DeleteMapping("/{levelId}/quiz/{quizId}/questions/{questionId}")
    public ResponseEntity<Void> deleteLevelQuizQuestion(
            @PathVariable Long levelId,
            @PathVariable Long quizId,
            @PathVariable Long questionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        quizService.deleteLevelQuizQuestion(levelId, quizId, questionId, userDetails.getUsername());
        return ResponseEntity.noContent().build();
    }
}
