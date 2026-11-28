package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.practice.BulkDeletePracticeProblemsRequest;
import com.miniprojects.learnandassessportal.dto.practice.PracticeSessionResponse;
import com.miniprojects.learnandassessportal.model.PracticeProblem;
import com.miniprojects.learnandassessportal.model.PracticeSubmission;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.AuditLogService;
import com.miniprojects.learnandassessportal.service.PracticeExecutionService;
import com.miniprojects.learnandassessportal.service.PracticeProblemService;
import com.miniprojects.learnandassessportal.service.PracticeProblemUploadService;
import com.miniprojects.learnandassessportal.service.PracticeSessionService;
import com.miniprojects.learnandassessportal.service.PracticeSubmissionService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 * Standalone practice-problems endpoints (not tied to a course).
 * Kept at /api/practice-problems for the global problem bank.
 */
@RestController
@RequestMapping("/api/practice-problems")
public class PracticeProblemController {
    private final PracticeProblemService practiceProblemService;
    private final PracticeProblemUploadService practiceProblemUploadService;
    private final PracticeSubmissionService practiceSubmissionService;
    private final PracticeExecutionService practiceExecutionService;
    private final com.miniprojects.learnandassessportal.repository.PracticeProgressRepository practiceProgressRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    /** Server-side practice sessions (STU-A10) — the entry gate the browser used to own. */
    private final PracticeSessionService practiceSessionService;

    public PracticeProblemController(
            PracticeProblemService practiceProblemService,
            PracticeProblemUploadService practiceProblemUploadService,
            PracticeSubmissionService practiceSubmissionService,
            PracticeExecutionService practiceExecutionService,
            com.miniprojects.learnandassessportal.repository.PracticeProgressRepository practiceProgressRepository,
            UserRepository userRepository,
            AuditLogService auditLogService,
            PracticeSessionService practiceSessionService) {
        this.practiceProblemService = practiceProblemService;
        this.practiceProblemUploadService = practiceProblemUploadService;
        this.practiceSubmissionService = practiceSubmissionService;
        this.practiceExecutionService = practiceExecutionService;
        this.practiceProgressRepository = practiceProgressRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
        this.practiceSessionService = practiceSessionService;
    }

    /* ---------------------------------------------------------------------- */
    /* Practice sessions (STU-A10)                                            */
    /* ---------------------------------------------------------------------- */

    /**
     * Opens — or reuses — the caller's server-side practice session.
     *
     * <p>Called by the "Start Practice" button. Idempotent so a reload, a second tab or
     * a double click cannot fork a session or reset its clock.</p>
     */
    @PostMapping("/session/start")
    public ResponseEntity<PracticeSessionResponse> startPracticeSession(
            @AuthenticationPrincipal UserDetails userDetails) {
        User user = requireUser(userDetails);
        return ResponseEntity.ok(practiceSessionService.startSession(user.getUserId()));
    }

    /**
     * The caller's live practice session.
     *
     * <p>Answers 404 when none is open, which is the truthful answer for a first visit or
     * a session that has ended or expired. The practice page treats 404 as "not started"
     * and routes the student back to the start screen.</p>
     */
    @GetMapping("/session")
    public ResponseEntity<PracticeSessionResponse> getPracticeSession(
            @AuthenticationPrincipal UserDetails userDetails) {
        User user = requireUser(userDetails);
        return ResponseEntity.of(practiceSessionService.currentSession(user.getUserId()));
    }

    /** Ends the caller's practice session. Idempotent — a second call closes nothing. */
    @PostMapping("/session/end")
    public ResponseEntity<Map<String, Object>> endPracticeSession(
            @AuthenticationPrincipal UserDetails userDetails) {
        User user = requireUser(userDetails);
        int ended = practiceSessionService.endSession(user.getUserId());
        return ResponseEntity.ok(Map.of("ended", ended));
    }

    @GetMapping
    public List<PracticeProblem> getAllProblems(@AuthenticationPrincipal UserDetails userDetails) {
        boolean isPrivileged = role(userDetails);
        List<PracticeProblem> problems = isPrivileged
                ? practiceProblemService.getAllProblems()
                : practiceProblemService.getPublishedProblems();
        return maskAnswers(problems, isPrivileged);
    }

    @GetMapping("/{problemId}")
    public ResponseEntity<PracticeProblem> getProblem(@PathVariable Long problemId,
            @AuthenticationPrincipal UserDetails userDetails) {
        boolean isPrivileged = role(userDetails);
        PracticeProblem problem = practiceProblemService.getProblemById(problemId);
        if (!isPrivileged && !Boolean.TRUE.equals(problem.getIsPublished())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found");
        }
        return ResponseEntity.ok(maskAnswers(problem, isPrivileged));
    }

    /** Run only public test cases against student's solution. No submission recorded. */
    @PostMapping("/{problemId}/run")
    public ResponseEntity<com.miniprojects.learnandassessportal.dto.practice.PracticeRunResponse> runCode(
            @PathVariable Long problemId,
            @RequestBody java.util.Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        PracticeProblem problem = practiceProblemService.getProblemById(problemId);
        if (!role(userDetails) && !Boolean.TRUE.equals(problem.getIsPublished())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        requirePracticeSessionForStudents(user);
        String sourceCode = body != null ? (body.get("sourceCode") != null ? body.get("sourceCode") : body.get("code")) : null;
        String stdin = body != null ? body.get("stdin") : null;
        String language = body != null && body.get("language") != null ? body.get("language") : "java";
        com.miniprojects.learnandassessportal.dto.practice.PracticeRunResponse result;
        if (stdin != null) {
            result = practiceExecutionService.runWithCustomInput(problemId, sourceCode, language, stdin, user.getUserId());
        } else {
            result = practiceExecutionService.runPublicTests(problemId, sourceCode, language, user.getUserId());
        }
        return ResponseEntity.ok(result);
    }

    /** Official evaluation against public + hidden test cases with 15s cooldown. */
    @PostMapping("/{problemId}/submit")
    public ResponseEntity<com.miniprojects.learnandassessportal.dto.practice.PracticeSubmitResponse> submitSolution(
            @PathVariable Long problemId,
            @RequestBody java.util.Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        PracticeProblem problem = practiceProblemService.getProblemById(problemId);
        if (!role(userDetails) && !Boolean.TRUE.equals(problem.getIsPublished())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        requirePracticeSessionForStudents(user);
        String sourceCode = body != null ? (body.get("sourceCode") != null ? body.get("sourceCode") : body.get("code")) : null;
        String language = body != null && body.get("language") != null ? body.get("language") : "java";
        com.miniprojects.learnandassessportal.dto.practice.PracticeSubmitResponse result =
                practiceExecutionService.submitSolution(problemId, sourceCode, language, user.getUserId());

        if ("SUBMISSION_COOLDOWN".equals(result.getStatus())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(result);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    /** The authenticated student's practice progress across all problems. */
    @GetMapping("/progress")
    public ResponseEntity<List<com.miniprojects.learnandassessportal.model.PracticeProgress>> getStudentProgress(
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        return ResponseEntity.ok(practiceProgressRepository.findByUser_UserId(user.getUserId()));
    }

    /** The authenticated student's own practice submissions (most recent first). */
    @GetMapping("/my-submissions")
    public ResponseEntity<List<PracticeSubmission>> getMySubmissions(
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        return ResponseEntity.ok(practiceSubmissionService.getUserSubmissions(user.getUserId()));
    }

    /** The authenticated student's submissions for a specific problem. */
    @GetMapping("/{problemId}/submissions")
    public ResponseEntity<List<PracticeSubmission>> getProblemSubmissions(
            @PathVariable Long problemId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        return ResponseEntity.ok(
                practiceSubmissionService.getUserSubmissions(user.getUserId()).stream()
                        .filter(s -> s.getProblem() != null && problemId.equals(s.getProblem().getProblemId()))
                        .toList()
        );
    }

    @PostMapping
    public ResponseEntity<PracticeProblem> createProblem(
            @RequestBody PracticeProblem problem,
            @AuthenticationPrincipal UserDetails userDetails) {
        assertInstructorOrAdmin(userDetails);
        PracticeProblem created = practiceProblemService.createProblem(problem);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{problemId}")
    public ResponseEntity<PracticeProblem> updateProblem(@PathVariable Long problemId,
            @RequestBody PracticeProblem problem,
            @AuthenticationPrincipal UserDetails userDetails) {
        assertInstructorOrAdmin(userDetails);
        return ResponseEntity.ok(practiceProblemService.updateProblem(problemId, problem));
    }

    @PatchMapping("/{problemId}/publish")
    public ResponseEntity<PracticeProblem> togglePublish(
            @PathVariable Long problemId,
            @AuthenticationPrincipal UserDetails userDetails) {
        assertInstructorOrAdmin(userDetails);
        return ResponseEntity.ok(practiceProblemService.togglePublishStatus(problemId));
    }

    /**
     * Removes a problem from the catalogue.
     *
     * <p>This is a SOFT delete. The practice library is platform-global and student
     * submissions are student-owned work, so the problem row, its test cases and every
     * {@code practice_submissions} record survive; the response reports how many were
     * preserved and the action is audited.</p>
     */
    @DeleteMapping("/{problemId}")
    public ResponseEntity<?> deleteProblem(
            @PathVariable Long problemId,
            @AuthenticationPrincipal UserDetails userDetails) {
        User actor = assertInstructorOrAdmin(userDetails);
        PracticeProblemService.ArchiveResult result = practiceProblemService.archiveProblem(problemId);
        auditArchive(actor, result, "practice problem");
        return ResponseEntity.ok(Map.of(
                "message", "Problem archived successfully",
                "archivedCount", result.archivedCount(),
                "preservedSubmissionCount", result.preservedSubmissionCount(),
                "problemIds", result.problemIds()));
    }

    @PostMapping("/bulk-delete")
    public ResponseEntity<?> bulkDeleteProblems(
            @RequestBody BulkDeletePracticeProblemsRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        User actor = assertInstructorOrAdmin(userDetails);
        PracticeProblemService.ArchiveResult result = practiceProblemService.archiveProblems(
                request != null ? request.getProblemIds() : null);
        auditArchive(actor, result, "practice problem");
        return ResponseEntity.ok(Map.of(
                "message", "Selected problems archived successfully",
                "archivedCount", result.archivedCount(),
                "preservedSubmissionCount", result.preservedSubmissionCount(),
                "problemIds", result.problemIds()));
    }

    // Backward-compatible route if any client still issues DELETE with raw array
    // body.
    @DeleteMapping("/bulk-delete")
    public ResponseEntity<?> bulkDeleteProblemsLegacy(
            @RequestBody(required = false) List<Long> problemIds,
            @AuthenticationPrincipal UserDetails userDetails) {
        User actor = assertInstructorOrAdmin(userDetails);
        PracticeProblemService.ArchiveResult result = practiceProblemService.archiveProblems(problemIds);
        auditArchive(actor, result, "practice problem");
        return ResponseEntity.ok(Map.of(
                "message", "Selected problems archived successfully",
                "archivedCount", result.archivedCount(),
                "preservedSubmissionCount", result.preservedSubmissionCount(),
                "problemIds", result.problemIds()));
    }

    /** Records who archived what, and how much student work the archive preserved. */
    private void auditArchive(User actor, PracticeProblemService.ArchiveResult result, String label) {
        try {
            auditLogService.logEvent(
                    actor.getEmail(),
                    actor.getRole().name(),
                    "PRACTICE_PROBLEM",
                    result.problemIds().toString(),
                    "PRACTICE_PROBLEM_ARCHIVED",
                    Map.of("archived", false),
                    Map.of("archived", true,
                            "problemIds", result.problemIds(),
                            "preservedSubmissionCount", result.preservedSubmissionCount()),
                    null,
                    null,
                    "Soft-deleted " + result.archivedCount() + " " + label + "(s); "
                            + result.preservedSubmissionCount() + " student submission(s) preserved");
        } catch (Exception ex) {
            // Auditing is best-effort: never fail a completed archive because the audit
            // write failed.
            org.slf4j.LoggerFactory.getLogger(PracticeProblemController.class)
                    .warn("Could not write practice-problem archive audit event: {}", ex.getMessage());
        }
    }

    @PostMapping("/upload-csv")
    public ResponseEntity<?> uploadPracticeProblemsCsv(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserDetails userDetails) {
        assertInstructorOrAdmin(userDetails);
        try {
            Map<String, Object> result = practiceProblemUploadService.uploadProblems(file);
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to process CSV: " + e.getMessage()));
        }
    }

    @GetMapping(value = "/template-csv", produces = "text/csv")
    public ResponseEntity<String> downloadPracticeTemplateCsv() {
        String csv = practiceProblemUploadService.getTemplateCsv();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=practice_questions_template.csv")
                .contentType(new MediaType("text", "csv"))
                .body(csv);
    }

    /**
     * STUDENT code execution must come from a live practice session (STU-A10).
     *
     * <p>This closes the gap the browser flag left open: {@code run}/{@code submit} are
     * the only endpoints that spend execution capacity and record student work, and they
     * used to accept it from any authenticated student. Instructors and admins are
     * deliberately exempt — they execute reference solutions against the same bank and
     * are not practicing.</p>
     */
    private void requirePracticeSessionForStudents(User user) {
        if (user.getRole() == User.Role.STUDENT) {
            practiceSessionService.requireActiveSession(user.getUserId());
        }
    }

    /** Resolves the authenticated caller, or 401 when the principal is unknown. */
    private User requireUser(UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    private User assertInstructorOrAdmin(UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (user.getRole() != User.Role.INSTRUCTOR && user.getRole() != User.Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Instructor or admin role required");
        }
        return user;
    }

    /** True only for instructor/admin so student callers never see answer-bearing fields. */
    private boolean role(UserDetails userDetails) {
        if (userDetails == null) return false;
        return userRepository.findByEmail(userDetails.getUsername())
                .map(u -> u.getRole() == User.Role.INSTRUCTOR || u.getRole() == User.Role.ADMIN)
                .orElse(false);
    }

    /** Strips sampleInput/expectedOutput/starterCode for student callers. */
    private List<PracticeProblem> maskAnswers(List<PracticeProblem> problems, boolean priviliged) {
        problems.forEach(p -> maskAnswers(p, priviliged));
        return problems;
    }

    /**
     * Projects a problem down to the fields a STUDENT may see.
     *
     * <p>This is an allowlist on purpose. The previous implementation returned the entity
     * unchanged under a javadoc that claimed it stripped answer-bearing fields — a dead
     * control. Hidden test cases live in the separate {@code test_cases} table and were
     * never exposed here, but anything answer-bearing added to {@code PracticeProblem}
     * later (a reference solution, an answer key, reviewer notes) would have been served
     * to every student automatically, with a comment asserting the opposite.</p>
     *
     * <p>The allowlist below is exactly the field set the practice UI renders. Adding a
     * column to the entity therefore requires an explicit decision here, and the unit
     * test in {@code PracticeProblemMaskingTest} fails if a newly added field is silently
     * copied through.</p>
     */
    PracticeProblem maskAnswers(PracticeProblem problem, boolean priviliged) {
        if (problem == null || priviliged) {
            return problem;
        }
        return PracticeProblem.builder()
                .problemId(problem.getProblemId())
                .title(problem.getTitle())
                .description(problem.getDescription())
                .difficulty(problem.getDifficulty())
                .platform(problem.getPlatform())
                .platformUrl(problem.getPlatformUrl())
                .starterCode(problem.getStarterCode())
                .examples(problem.getExamples())
                .constraints(problem.getConstraints())
                .sampleInput(problem.getSampleInput())
                .expectedOutput(problem.getExpectedOutput())
                .tags(problem.getTags())
                .problemOrder(problem.getProblemOrder())
                .category(problem.getCategory())
                .slug(problem.getSlug())
                .methodName(problem.getMethodName())
                .returnType(problem.getReturnType())
                .parameterDef(problem.getParameterDef())
                .inputFormat(problem.getInputFormat())
                .outputFormat(problem.getOutputFormat())
                .explanation(problem.getExplanation())
                .timeLimit(problem.getTimeLimit())
                .memoryLimit(problem.getMemoryLimit())
                .isPublished(problem.getIsPublished())
                .build();
    }
}
