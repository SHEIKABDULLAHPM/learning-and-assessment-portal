package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.QuizResultResponse;
import com.miniprojects.learnandassessportal.dto.QuizSubmissionRequest;
import com.miniprojects.learnandassessportal.model.Question;
import com.miniprojects.learnandassessportal.model.Quiz;
import com.miniprojects.learnandassessportal.model.QuizAttempt;
import com.miniprojects.learnandassessportal.model.QuizAttemptQuestion;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.QuizService;
import com.miniprojects.learnandassessportal.service.QuizUploadService;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/modules/{moduleId}/quizzes")
public class QuizController {

    @Autowired
    private QuizService quizService;

    @Autowired
    private QuizUploadService quizUploadService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuthorizationPolicyService authorizationPolicyService;

    /**
     * Bulk upload quiz questions from a CSV file.
     * Required columns: Question, Code, Option 1, Option 2, Option 3, Option 4,
     * Answer.
     * Parses questions from the CSV and saves them as a quiz mapped to the given
     * module.
     */
    @PostMapping("/upload")
    public ResponseEntity<?> uploadQuizFile(
            @PathVariable Integer moduleId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "title", defaultValue = "Module Quiz") String title,
            @RequestParam(value = "description", defaultValue = "Uploaded Quiz") String description,
            @RequestParam(value = "questionsPerAttempt", required = false) Integer questionsPerAttempt,
            @RequestParam(value = "durationMinutes", required = false) Integer durationMinutes,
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
                // Clamp to the pool size so the configured QPA is never larger than the pool.
                quiz.setQuestionsPerAttempt(Math.min(questionsPerAttempt, questions.size()));
            }
            if (durationMinutes != null && durationMinutes > 0) {
                quiz.setDurationMinutes(durationMinutes);
            }

            Quiz savedQuiz = quizService.saveQuiz(moduleId, quiz, userDetails.getUsername());

            return ResponseEntity.ok(Map.of(
                    "quiz", savedQuiz,
                    "questionsCount", questions.size(),
                    "message", "Successfully uploaded " + questions.size() + " questions."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                    "error", "Failed to process the uploaded file"));
        }
    }

    /**
     * Preview parsed questions from a file without saving.
     * Allows the instructor to review before confirming.
     */
    @PostMapping("/upload/preview")
    public ResponseEntity<?> previewUploadedQuiz(
            @PathVariable Integer moduleId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        try {
            List<Question> questions = quizUploadService.processUploadedFile(file);
            return ResponseEntity.ok(Map.of(
                    "questions", questions,
                    "questionsCount", questions.size()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                    "error", "Failed to process the uploaded file"));
        }
    }

    @PostMapping
    public ResponseEntity<Quiz> saveQuiz(
            @PathVariable Integer moduleId,
            @RequestBody Quiz quiz,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Quiz savedQuiz = quizService.saveQuiz(moduleId, quiz, userDetails.getUsername());
        return ResponseEntity.ok(savedQuiz);
    }

    /**
     * Get all saved quizzes for a module (for instructor management).
     */
    @GetMapping
    public ResponseEntity<List<Quiz>> getQuizzesByModule(
            @PathVariable Integer moduleId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        List<Quiz> quizzes = quizService.getQuizzesByModule(moduleId, userDetails.getUsername());
        return ResponseEntity.ok(quizzes);
    }

    /**
     * Get a single quiz by ID.
     */
    @GetMapping("/{quizId}")
    public ResponseEntity<Quiz> getQuizById(
            @PathVariable Integer moduleId,
            @PathVariable Long quizId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Quiz quiz = quizService.getQuizById(quizId, userDetails.getUsername());
        return ResponseEntity.ok(quiz);
    }

    /**
     * Get a randomized quiz for a student attempt.
     * Randomly selects questions from the question pool and randomizes
     * both question order and option order for each attempt.
     */
    @GetMapping("/random")
    public ResponseEntity<?> getRandomizedQuiz(
            @PathVariable Integer moduleId,
            @RequestParam(value = "numQuestions", defaultValue = "10") int numQuestions,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        try {
            Quiz randomizedQuiz = quizService.getRandomizedQuizForModule(
                    moduleId, numQuestions, userDetails.getUsername());
            if (randomizedQuiz == null) {
                return ResponseEntity.ok(Map.of(
                        "error", "No quiz questions available for this module."));
            }
            return ResponseEntity.ok(randomizedQuiz);
        } catch (ResponseStatusException rse) {
            throw rse;
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                    "error", "Failed to generate randomized quiz."));
        }
    }

    /**
     * Start (or resume) a server-authoritative module-quiz attempt for the
     * current student. Persists a random QPA-aware frozen subset on first open
     * and returns the SAME attempt + subset on re-entry (refresh / navigation),
     * so the served questions, timer, and scoring stay consistent.
     */
    @GetMapping("/start")
    public ResponseEntity<?> startQuizAttempt(
            @PathVariable Integer moduleId,
            @RequestParam(value = "quizId", required = false) Long quizId,
            @RequestParam(value = "reattempt", defaultValue = "false") boolean reattempt,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Integer studentId = resolveStudentId(userDetails, null);
        authorizationPolicyService.assertModuleAccess(moduleId, userDetails.getUsername());

        QuizAttempt attempt = quizService.beginModuleQuizAttempt(moduleId, studentId, quizId, reattempt);
        if (attempt == null) {
            return ResponseEntity.ok(Map.of("error", "No quiz questions available for this module."));
        }

        List<QuizAttemptQuestion> drawn = quizService.getAttemptQuestions(attempt.getAttemptId());
        List<Map<String, Object>> questionList = new java.util.ArrayList<>();
        if (drawn != null) {
            for (QuizAttemptQuestion qaq : drawn) {
                com.miniprojects.learnandassessportal.model.Question q = qaq.getQuestion();
                Map<String, Object> qInfo = new java.util.LinkedHashMap<>();
                qInfo.put("questionId", q.getQuestionId());
                qInfo.put("questionText", q.getQuestionText());
                qInfo.put("code", q.getCode());
                qInfo.put("optionA", q.getOptionA());
                qInfo.put("optionB", q.getOptionB());
                qInfo.put("optionC", q.getOptionC());
                qInfo.put("optionD", q.getOptionD());
                qInfo.put("marks", q.getMarks());
                qInfo.put("answer", qaq.getStudentAnswer());
                questionList.add(qInfo);
            }
        }

        Quiz quiz = attempt.getQuiz();
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("quizId", quiz.getQuizId());
        result.put("title", quiz.getTitle());
        result.put("description", quiz.getDescription());
        result.put("moduleId", moduleId);
        result.put("attemptId", attempt.getAttemptId());
        result.put("questions", questionList);
        result.put("questionCount", questionList.size());
        result.put("questionsPerAttempt", questionList.size());
        result.put("poolSize", questionList.size());
        result.put("totalMarks", attempt.getTotalMarks());
        result.put("durationMinutes", quiz.getDurationMinutes());
        result.put("published", quiz.getPublished());
        result.put("marksPerQuestion", quiz.getMarksPerQuestion());
        result.put("passingPercentage", quiz.getPassingPercentage());
        result.put("startedAt", attempt.getStartedAt());
        result.put("deadlineAt", attempt.getDeadlineAt());
        result.put("submitted", attempt.getSubmittedAt() != null);
        result.put("alreadyPassed", quizService.hasStudentPassedModule(studentId, moduleId));
        return ResponseEntity.ok(result);
    }

    /**
     * Student submits answers — server evaluates, saves attempt, and returns score.
     */
    @PostMapping("/{quizId}/submit")
    public ResponseEntity<QuizResultResponse> submitQuiz(
            @PathVariable Integer moduleId,
            @PathVariable Long quizId,
            @RequestBody QuizSubmissionRequest submission,
            @AuthenticationPrincipal UserDetails userDetails) {
        Integer resolvedUserId = resolveStudentId(userDetails, submission.getUserId());
        submission.setUserId(resolvedUserId);
        // Enforce enrollment + sequential module unlock server-side (client gating is
        // not enough) so a student cannot submit a locked/foreign module's quiz.
        authorizationPolicyService.assertModuleAccess(moduleId, userDetails.getUsername());
        QuizResultResponse result = quizService.evaluateAndSaveAttempt(moduleId, quizId, submission);
        return ResponseEntity.ok(result);
    }

    /**
     * Get quiz attempts for a student in this module.
     */
    @GetMapping("/attempts")
    public ResponseEntity<List<QuizAttempt>> getAttemptsByStudentAndModule(
            @PathVariable Integer moduleId,
            @RequestParam(required = false) Integer userId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Integer resolvedUserId = resolveStudentId(userDetails, userId);
        List<QuizAttempt> attempts = quizService.getAttemptsByStudentAndModule(resolvedUserId, moduleId);
        return ResponseEntity.ok(attempts);
    }

    /**
     * Check whether the student has already passed this module's quiz.
     */
    @GetMapping("/pass-status")
    public ResponseEntity<Map<String, Boolean>> checkPassStatus(
            @PathVariable Integer moduleId,
            @RequestParam(required = false) Integer userId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Integer resolvedUserId = resolveStudentId(userDetails, userId);
        boolean passed = quizService.hasStudentPassedModule(resolvedUserId, moduleId);
        return ResponseEntity.ok(Map.of("passed", passed));
    }

    /**
     * Get all quiz attempts for a specific quiz.
     */
    @GetMapping("/{quizId}/attempts")
    public ResponseEntity<List<QuizAttempt>> getAttemptsByQuiz(
            @PathVariable Integer moduleId,
            @PathVariable Long quizId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        List<QuizAttempt> attempts = quizService.getAttemptsByQuiz(quizId, userDetails.getUsername());
        return ResponseEntity.ok(attempts);
    }

    @DeleteMapping("/{quizId}")
    public ResponseEntity<Void> deleteQuiz(
            @PathVariable Integer moduleId,
            @PathVariable Long quizId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        quizService.deleteQuiz(moduleId, quizId, userDetails.getUsername());
        return ResponseEntity.noContent().build();
    }

    /**
     * Update an existing quiz's title / description / Questions-Per-Attempt.
     * Fields are applied selectively (only non-null fields are updated); QPA is
     * clamped to the pool size server-side.
     */
    @PutMapping("/{quizId}")
    public ResponseEntity<Quiz> updateQuizSettings(
            @PathVariable Integer moduleId,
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

        Quiz updated = quizService.updateQuizSettings(
                moduleId,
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

    @PatchMapping("/{quizId}/publish")
    public ResponseEntity<Quiz> toggleQuizPublish(
            @PathVariable Integer moduleId,
            @PathVariable Long quizId,
            @RequestParam boolean published,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Quiz updated = quizService.toggleQuizPublish(moduleId, quizId, published, userDetails.getUsername());
        return ResponseEntity.ok(updated);
    }

    private Integer resolveStudentId(UserDetails userDetails, Integer requestedUserId) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (user.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Student role required");
        }
        if (requestedUserId != null && !requestedUserId.equals(user.getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cannot act on another student");
        }
        return user.getUserId();
    }
}
