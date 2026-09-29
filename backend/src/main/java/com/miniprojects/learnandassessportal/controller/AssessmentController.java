package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentCategoryRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentTypeRepository;
import com.miniprojects.learnandassessportal.repository.ExecutionJobRepository;
import com.miniprojects.learnandassessportal.service.AssessmentService;
import com.miniprojects.learnandassessportal.service.BookingEngine;
import com.miniprojects.learnandassessportal.service.AssessmentQuestionUploadService;
import com.miniprojects.learnandassessportal.service.ExecutionSchedulerService;
import com.miniprojects.learnandassessportal.service.ExecutionPoolManager;
import com.miniprojects.learnandassessportal.service.LinuxEnvironmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.service.LevelProgressionService;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/assessments")
public class AssessmentController {

    private final AssessmentService assessmentService;

    private final AssessmentQuestionUploadService assessmentQuestionUploadService;

    private final LinuxEnvironmentService linuxEnvironmentService;

    private final UserRepository userRepository;

    private final AssessmentCategoryRepository assessmentCategoryRepository;

    private final AssessmentTypeRepository assessmentTypeRepository;

    private final com.miniprojects.learnandassessportal.repository.InstructorTypeAssignmentRepository instructorTypeAssignmentRepository;

    private final ExecutionSchedulerService executionSchedulerService;

    private final ExecutionPoolManager executionPoolManager;

    private final ExecutionJobRepository executionJobRepository;

    private final LevelProgressionService levelProgressionService;
    private final BookingEngine bookingEngine;

    // ─── Assessment Category & Type (Instructor-accessible reads) ───

    @GetMapping("/categories/enabled")
    public List<AssessmentCategory> getEnabledCategories(@AuthenticationPrincipal UserDetails userDetails) {
        List<AssessmentCategory> allEnabled = assessmentCategoryRepository.findByEnabledTrueOrderByDisplayOrderAsc();
        if (userDetails == null) {
            return allEnabled;
        }
        User user = userRepository.findByEmail(userDetails.getUsername()).orElse(null);
        // ADMIN always sees all categories.
        // Non-ADMIN (Instructor) sees ONLY categories that have at least one type explicitly assigned.
        // There is no "allow all" fallback — an instructor with zero assignments sees nothing.
        if (user == null || user.getRole() == User.Role.ADMIN) {
            return allEnabled;
        }
        List<Long> assignedTypeIds = instructorTypeAssignmentRepository.findAssignedTypeIdsByUserId(user.getUserId());
        if (assignedTypeIds.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return allEnabled.stream()
                .filter(cat -> assessmentTypeRepository.findByCategory_CategoryIdAndEnabledTrueOrderByDisplayOrderAsc(cat.getCategoryId())
                        .stream().anyMatch(t -> assignedTypeIds.contains(t.getTypeId())))
                .collect(java.util.stream.Collectors.toList());
    }

    @GetMapping("/categories/{categoryId}/types/enabled")
    public List<AssessmentType> getEnabledTypesByCategory(
            @PathVariable Long categoryId,
            @AuthenticationPrincipal UserDetails userDetails) {
        List<AssessmentType> allTypes = assessmentTypeRepository.findByCategory_CategoryIdAndEnabledTrueOrderByDisplayOrderAsc(categoryId);
        if (userDetails == null) {
            return allTypes;
        }
        User user = userRepository.findByEmail(userDetails.getUsername()).orElse(null);
        // ADMIN always sees all types.
        // Instructors see ONLY explicitly assigned types — no fallback.
        if (user == null || user.getRole() == User.Role.ADMIN) {
            return allTypes;
        }
        List<Long> assignedTypeIds = instructorTypeAssignmentRepository.findAssignedTypeIdsByUserId(user.getUserId());
        if (assignedTypeIds.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return allTypes.stream()
                .filter(t -> assignedTypeIds.contains(t.getTypeId()))
                .collect(java.util.stream.Collectors.toList());
    }


    // ─── Assessment CRUD (Instructor) ─────────────────────────────

    @PostMapping
    public ResponseEntity<Assessment> createAssessment(
            @RequestBody CreateAssessmentRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Assessment assessment = assessmentService.createAssessment(request, userDetails.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(assessment);
    }

    @GetMapping
    public ResponseEntity<List<Assessment>> getAllAssessments(
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(assessmentService.getAllAssessmentsFor(userDetails.getUsername()));
    }

    @GetMapping("/available")
    public ResponseEntity<List<Assessment>> getAvailableAssessments() {
        return ResponseEntity.ok(assessmentService.getAvailableAssessments());
    }

    @GetMapping("/{assessmentId}/unlock-status")
    public ResponseEntity<Map<String, Object>> getAssessmentUnlockStatus(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) Integer userId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Integer resolvedUserId = resolveStudentId(userDetails, userId);
        return ResponseEntity.ok(assessmentService.checkAssessmentUnlock(assessmentId, resolvedUserId));
    }

    @GetMapping("/mine")
    public ResponseEntity<List<Assessment>> getMyAssessments(
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(assessmentService.getAssessmentsByInstructor(userDetails.getUsername()));
    }

    @GetMapping("/{assessmentId}")
    public ResponseEntity<Assessment> getAssessment(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return ResponseEntity.ok(
                assessmentService.stripHiddenTestCases(
                        assessmentService.getAssessmentForReader(assessmentId, userDetails.getUsername())));
    }

    @GetMapping("/by-course/{courseId}")
    public ResponseEntity<?> getAssessmentByCourse(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        assessmentService.assertReadCourseAccess(courseId, userDetails.getUsername());
        Assessment assessment = assessmentService.getAssessmentByCourse(courseId);
        if (assessment == null) {
            return ResponseEntity.ok(Map.of("exists", false));
        }
        return ResponseEntity.ok(assessmentService.stripHiddenTestCases(assessment));
    }

    @GetMapping("/by-level/{levelId}")
    public ResponseEntity<?> getAssessmentByLevel(
            @PathVariable Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        Assessment assessment = assessmentService.getAssessmentByLevel(levelId);
        if (assessment == null) {
            return ResponseEntity.ok(Map.of("exists", false));
        }
        // Verify the caller has access to the course this assessment belongs to
        assessmentService.assertReadCourseAccess(assessment.getCourse().getCourseId(), userDetails.getUsername());
        // Level-wise isolation: students may only read this level's assessment when
        // the level is content-accessible (unlocked). Instructors/admins pass through
        // for management.
        User caller = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (caller.getRole() == User.Role.STUDENT) {
            levelProgressionService.assertLevelContentAccessible(caller.getUserId(), levelId);
        }
        return ResponseEntity.ok(assessmentService.stripHiddenTestCases(assessment));
    }

    @PostMapping("/ensure-for-course/{courseId}")
    public ResponseEntity<Assessment> ensureAssessmentForCourse(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Assessment assessment = assessmentService.ensureAssessmentForCourse(courseId, userDetails.getUsername());
        return ResponseEntity.ok(assessment);
    }

    @DeleteMapping("/{assessmentId}")
    public ResponseEntity<?> deleteAssessment(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        assessmentService.deleteAssessment(assessmentId, userDetails.getUsername());
        return ResponseEntity.ok(Map.of("message", "Assessment deleted successfully"));
    }

    @PutMapping("/{assessmentId}/settings")
    public ResponseEntity<Assessment> updateAssessmentSettings(
            @PathVariable Long assessmentId,
            @RequestBody CreateAssessmentRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Assessment assessment = assessmentService.updateAssessmentSettings(
                assessmentId, request, userDetails.getUsername());
        return ResponseEntity.ok(assessment);
    }

    @GetMapping("/{assessmentId}/proctoring-policy")
    public ResponseEntity<ProctoringPolicy> getProctoringPolicy(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(assessmentService.getProctoringPolicy(assessmentId, userDetails.getUsername()));
    }

    @PutMapping("/{assessmentId}/proctoring-policy")
    public ResponseEntity<ProctoringPolicy> updateProctoringPolicy(
            @PathVariable Long assessmentId,
            @RequestBody ProctoringPolicyRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(
                assessmentService.updateProctoringPolicy(assessmentId, request, userDetails.getUsername()));
    }

    @PostMapping("/{assessmentId}/proctoring-policy/reset")
    public ResponseEntity<ProctoringPolicy> resetProctoringPolicy(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(
                assessmentService.resetProctoringPolicy(assessmentId, userDetails.getUsername()));
    }

    @GetMapping("/{assessmentId}/proctoring-policy/preview")
    public ResponseEntity<Map<String, Object>> previewProctoringPolicy(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(
                assessmentService.previewProctoringPolicy(assessmentId, userDetails.getUsername()));
    }

    @GetMapping("/{assessmentId}/proctoring-policy/state")
    public ResponseEntity<Map<String, Object>> getProctoringPolicyState(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(
                assessmentService.getProctoringPolicyState(assessmentId, userDetails.getUsername()));
    }

    // ─── Question Management (Instructor) ─────────────────────────

    @PostMapping("/{assessmentId}/questions")
    public ResponseEntity<AssessmentQuestion> addQuestion(
            @PathVariable Long assessmentId,
            @RequestBody AssessmentQuestionRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(assessmentService.addQuestion(assessmentId, request, userDetails.getUsername()));
    }

    @GetMapping("/{assessmentId}/questions")
    public ResponseEntity<List<QuestionResponse>> getQuestions(@PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(assessmentService.getQuestionResponses(assessmentId, userDetails.getUsername()));
    }

    @DeleteMapping("/questions/{questionId}")
    public ResponseEntity<?> deleteQuestion(
            @PathVariable Long questionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        assessmentService.deleteQuestion(questionId, userDetails.getUsername());
        return ResponseEntity.ok(Map.of("message", "Question deleted successfully"));
    }

    @DeleteMapping("/{assessmentId}/questions")
    public ResponseEntity<?> deleteAllAssessmentQuestions(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        int deleted = assessmentService.deleteAllAssessmentQuestions(assessmentId, userDetails.getUsername());
        return ResponseEntity.ok(Map.of("message", "All questions deleted successfully", "deleted", deleted));
    }

    @PutMapping("/questions/{questionId}")
    public ResponseEntity<AssessmentQuestion> updateQuestion(
            @PathVariable Long questionId,
            @RequestBody AssessmentQuestionRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return ResponseEntity.ok(assessmentService.updateQuestion(questionId, request, userDetails.getUsername()));
    }

    @PostMapping("/{assessmentId}/questions/upload-csv")
    public ResponseEntity<?> uploadQuestionsCsv(
            @PathVariable Long assessmentId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        try {
            Map<String, Object> result = assessmentQuestionUploadService.uploadQuestions(
                    assessmentId, file, userDetails.getUsername());
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to process CSV: " + e.getMessage()));
        }
    }

    /**
     * Validates and previews a CSV upload WITHOUT importing — every row is shown
     * with its status (OK / ERROR + message) so the instructor can fix the sheet
     * before confirming the real import.
     */
    @PostMapping("/{assessmentId}/questions/upload-csv/preview")
    public ResponseEntity<?> previewQuestionsCsv(
            @PathVariable Long assessmentId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        try {
            Map<String, Object> result = assessmentQuestionUploadService.previewUpload(
                    assessmentId, file, userDetails.getUsername());
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (org.springframework.web.server.ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to preview CSV: " + e.getMessage()));
        }
    }

    @GetMapping(value = "/questions/template-csv", produces = "text/csv")
    public ResponseEntity<String> downloadAssessmentTemplateCsv(
            @RequestParam(value = "mode", required = false, defaultValue = "coding") String mode) {
        String csv = assessmentQuestionUploadService.getTemplateCsv(mode);
        String filename = "mcq".equalsIgnoreCase(mode) ? "mcq_questions_template.csv"
                : "linux".equalsIgnoreCase(mode) ? "linux_script_questions_template.csv"
                : "assessment_questions_template.csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .contentType(new MediaType("text", "csv"))
                .body(csv);
    }

    // ─── Section-scoped bulk question upload (Instructor) ───────────
    //
    // The section is part of the URL, so the template format, the validation and
    // the section every question is filed under are all fixed by the request.
    // There is no "Section" column to mistype and no client-chosen mode.

    /** Section-derived CSV template for one section (format taken from its category/type). */
    @GetMapping(value = "/{assessmentId}/questions/sections/{sectionId}/template-csv", produces = "text/csv")
    public ResponseEntity<?> downloadSectionTemplateCsv(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        try {
            String csv = assessmentQuestionUploadService.getSectionTemplate(
                    assessmentId, sectionId, userDetails.getUsername());
            String filename = assessmentQuestionUploadService.getSectionTemplateFileName(
                    assessmentId, sectionId, userDetails.getUsername());
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                    .contentType(new MediaType("text", "csv"))
                    .body(csv);
        } catch (org.springframework.web.server.ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            // Map.of serialises safely; hand-built JSON breaks on quotes/newlines in
            // the message, which these validation messages legitimately contain.
            return ResponseEntity.badRequest().body(Map.of("error",
                    e.getMessage() == null ? "Failed to build template" : e.getMessage()));
        }
    }

    /** The question format configured for a section ("coding" / "mcq" / "linux"). */
    @GetMapping("/{assessmentId}/questions/sections/{sectionId}/format")
    public ResponseEntity<Map<String, Object>> getSectionQuestionFormat(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        String format = assessmentQuestionUploadService.getSectionQuestionFormat(
                assessmentId, sectionId, userDetails.getUsername());
        return ResponseEntity.ok(Map.of("sectionId", sectionId, "format", format));
    }

    /** Validate + preview a section-scoped CSV WITHOUT importing anything. */
    @PostMapping("/{assessmentId}/questions/sections/{sectionId}/upload-csv/preview")
    public ResponseEntity<?> previewSectionQuestionsCsv(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        try {
            return ResponseEntity.ok(assessmentQuestionUploadService.previewSectionUpload(
                    assessmentId, sectionId, file, userDetails.getUsername()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (org.springframework.web.server.ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to preview CSV: " + e.getMessage()));
        }
    }

    /** Import a section-scoped CSV; every imported question is bound to this section. */
    @PostMapping("/{assessmentId}/questions/sections/{sectionId}/upload-csv")
    public ResponseEntity<?> uploadSectionQuestionsCsv(
            @PathVariable Long assessmentId,
            @PathVariable Long sectionId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        try {
            return ResponseEntity.ok(assessmentQuestionUploadService.uploadSectionQuestions(
                    assessmentId, sectionId, file, userDetails.getUsername()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (org.springframework.web.server.ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Failed to import CSV: " + e.getMessage()));
        }
    }

    // ─── Linux Marked Sheet (Instructor) ──────────────────────────

    @GetMapping("/{assessmentId}/linux-marked-sheet")
    public ResponseEntity<Map<String, Object>> getLinuxMarkedSheet(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return ResponseEntity.ok(assessmentService.getLinuxMarkedSheet(assessmentId, userDetails.getUsername()));
    }

    @PutMapping("/{assessmentId}/linux-marked-sheet")
    public ResponseEntity<Map<String, Object>> updateLinuxMarkedSheet(
            @PathVariable Long assessmentId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        String script = body == null ? null : body.get("script");
        return ResponseEntity.ok(assessmentService.updateLinuxMarkedSheet(assessmentId, script, userDetails.getUsername()));
    }

    // ─── Student Question Assignment ──────────────────────────────

    @GetMapping("/{assessmentId}/my-questions")
    public ResponseEntity<List<AssessmentQuestion>> getMyQuestions(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) Integer userId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Integer resolvedUserId = resolveStudentId(userDetails, userId);
        return ResponseEntity.ok(assessmentService.getStudentQuestions(
                assessmentId, resolvedUserId, userDetails.getUsername()));
    }

    // ─── Booking System ───────────────────────────────────────────
    // Old per-assessment slot booking endpoints moved to the Booking System:
    // /api/student/bookings (StudentBookingController) and /api/admin/booking-slots.

    // ─── Code Execution (Student) ─────────────────────────────────

    @PostMapping("/run")
    public ResponseEntity<AssessmentCodeRunResponse> runCode(
            @RequestBody AssessmentCodeSubmitRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        request.setUserId(resolveStudentId(userDetails, request.getUserId()));
        return ResponseEntity.ok(assessmentService.runCode(request));
    }

    @PostMapping("/submit")
    public ResponseEntity<AssessmentCodeRunResponse> submitCode(
            @RequestBody AssessmentCodeSubmitRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        request.setUserId(resolveStudentId(userDetails, request.getUserId()));
        return ResponseEntity.ok(assessmentService.submitCode(request));
    }

    // ─── Execution Job Status (Student/Instructor) ────────────────

    /**
     * Get the execution job status for a specific question in the current attempt.
     * Returns the latest execution job with real-time status updates.
     */
    @GetMapping("/{assessmentId}/execution-status")
    public ResponseEntity<Map<String, Object>> getExecutionStatus(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) Long jobId,
            @RequestParam(required = false) Long attemptId,
            @RequestParam(required = false) Long questionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        ExecutionJob job = null;
        if (jobId != null) {
            job = executionJobRepository.findById(jobId).orElse(null);
        } else if (attemptId != null && questionId != null) {
            job = executionJobRepository
                    .findTopByAttempt_AttemptIdAndQuestion_QuestionIdAndIsFinalSubmissionTrueOrderByCreatedAtDesc(
                            attemptId, questionId)
                    .orElse(null);
        }

        if (job == null) {
            return ResponseEntity.ok(Map.of("status", "NO_JOB", "jobId", null));
        }

        // Security: students can only see their own jobs
        if (user.getRole() == User.Role.STUDENT && !job.getStudent().getUserId().equals(user.getUserId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cannot view another student's execution jobs");
        }

        java.util.LinkedHashMap<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("jobId", job.getJobId());
        result.put("status", job.getStatus().name());
        result.put("resultStatus", job.getResultStatus() != null ? job.getResultStatus().name() : null);
        result.put("errorCategory", job.getErrorCategory() != null ? job.getErrorCategory().name() : null);
        result.put("pool", job.getExecutionPool() != null ? job.getExecutionPool().name() : null);
        result.put("output", job.getOutput());
        result.put("error", job.getError());
        result.put("cpuTime", job.getCpuTime());
        result.put("memory", job.getMemory());
        result.put("retryCount", job.getRetryCount());
        result.put("createdAt", job.getCreatedAt());
        result.put("startedAt", job.getStartedAt());
        result.put("completedAt", job.getCompletedAt());
        return ResponseEntity.ok(result);
    }

    /**
     * Get all execution jobs for a specific assessment and attempt.
     */
    @GetMapping("/{assessmentId}/execution-jobs")
    public ResponseEntity<List<ExecutionJob>> getExecutionJobs(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) Long attemptId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (attemptId != null) {
            List<ExecutionJob> jobs = executionJobRepository.findByAttempt_AttemptIdOrderByCreatedAtDesc(attemptId);
            // Students can only see their own execution jobs
            if (user.getRole() == User.Role.STUDENT) {
                jobs = jobs.stream()
                        .filter(j -> j.getStudent() != null && j.getStudent().getUserId().equals(user.getUserId()))
                        .toList();
            }
            return ResponseEntity.ok(jobs);
        }
        return ResponseEntity.ok(List.of());
    }

    /**
     * Get execution pool status (for instructors/admins monitoring capacity).
     */
    @GetMapping("/pools/status")
    public ResponseEntity<Map<String, Object>> getPoolStatus(
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(executionPoolManager.getPoolStatus());
    }

    /**
     * Comprehensive execution system status for admin monitoring.
     * Shows pool utilization, queue depth, error rates, and worker health.
     */
    @GetMapping("/execution/system-status")
    public ResponseEntity<Map<String, Object>> getExecutionSystemStatus(
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (user.getRole() != User.Role.ADMIN && user.getRole() != User.Role.INSTRUCTOR) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin or instructor role required");
        }
        return ResponseEntity.ok(executionSchedulerService.getExecutionSystemStatus());
    }

    /**
     * Worker health check: verifies each pool executor is responsive.
     */
    @GetMapping("/execution/worker-health")
    public ResponseEntity<Map<String, Object>> getWorkerHealth(
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (user.getRole() != User.Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin role required");
        }
        return ResponseEntity.ok(executionSchedulerService.getWorkerHealth());
    }

    /**
     * Dedicated MCQ answer save endpoint.
     * Saves the student's selected option without scoring — correctAnswer is never returned.
     * Actual MCQ scoring happens in finishAssessment.
     */
    @PostMapping("/{assessmentId}/questions/{questionId}/mcq-answer")
    public ResponseEntity<Map<String, Object>> saveMcqAnswer(
            @PathVariable Long assessmentId,
            @PathVariable Long questionId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Integer userId = resolveStudentId(userDetails, null);
        String selectedOption = body.get("selectedOption");
        String saved = assessmentService.saveMcqAnswer(assessmentId, questionId, userId, selectedOption);
        return ResponseEntity.ok(Map.of("saved", true, "selectedOption", saved));
    }

    /**
     * Dedicated script-answer save endpoint for Linux/script assessment questions.
     * Stores the student's written script/answer. Auto-scored at finish time from
     * the question's check command(s); without a check command it stays pending
     * manual review.
     */
    @PostMapping("/{assessmentId}/questions/{questionId}/script-answer")
    public ResponseEntity<Map<String, Object>> saveScriptAnswer(
            @PathVariable Long assessmentId,
            @PathVariable Long questionId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Integer userId = resolveStudentId(userDetails, null);
        String script = body.get("script");
        String saved = assessmentService.saveScriptAnswer(assessmentId, questionId, userId, script);
        return ResponseEntity.ok(Map.of("saved", true, "script", saved));
    }

    // ─── Linux Assessment Live Progress (Student) ───────────────

    /**
     * Per-question evaluation status + compact summary for a Linux assessment
     * (pure read of the latest script submissions — nothing is executed).
     */
    @GetMapping("/{assessmentId}/linux-progress")
    public ResponseEntity<Map<String, Object>> getLinuxProgress(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Integer userId = resolveStudentId(userDetails, null);
        return ResponseEntity.ok(assessmentService.getLinuxProgress(assessmentId, userId));
    }

    /**
     * The student's CURRENT section-wise marks, counts and pass status, recomputed from
     * persisted answers on every call.
     *
     * <p>Read-only, and produced by the same scoring step the final result persists, so the
     * exam shell's live figure is authoritative rather than a client-side estimate and can
     * never disagree with the recorded result. The per-section shape is identical to the
     * final {@code sectionResults}, and the overall is aggregated from those sections.
     */
    @GetMapping("/{assessmentId}/section-progress")
    public ResponseEntity<SectionProgressResponse> getSectionProgress(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Integer userId = resolveStudentId(userDetails, null);
        return ResponseEntity.ok(assessmentService.getSectionProgress(assessmentId, userId));
    }

    /**
     * Runs the assessment's marked sheet against the student's current container
     * state and returns the refreshed per-question status + summary. Never marks
     * a question Passed when the environment is unavailable (stays PENDING).
     */
    @PostMapping("/{assessmentId}/linux-progress/evaluate")
    public ResponseEntity<Map<String, Object>> evaluateLinuxProgress(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Integer userId = resolveStudentId(userDetails, null);
        return ResponseEntity.ok(assessmentService.evaluateLinuxProgress(assessmentId, userId));
    }

    // ─── Finish Assessment (Student) ──────────────────────────────

    @PostMapping("/{assessmentId}/finish")
    public ResponseEntity<AssessmentResultResponse> finishAssessment(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) Integer userId,
            @RequestBody(required = false) FinishAssessmentRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        Integer resolvedUserId = resolveStudentId(userDetails, userId);
        Integer bookmarkedCount = (request != null && request.getBookmarkedQuestionIds() != null)
                ? request.getBookmarkedQuestionIds().size() : null;
        AssessmentResultResponse result = assessmentService.finishAssessment(assessmentId, resolvedUserId, bookmarkedCount);
        try {
            linuxEnvironmentService.stopEnvironment(assessmentId, resolvedUserId);
        } catch (Exception ignored) {
            // environment cleanup is best-effort; never break the result flow
        }
        return ResponseEntity.ok(result);
    }

    // ─── Time Extension (Instructor/Admin) ────────────────────────

    @PostMapping("/{assessmentId}/time-extension")
    public ResponseEntity<?> grantTimeExtension(
            @PathVariable Long assessmentId,
            @RequestBody TimeExtensionRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        // Slot-level extension: extend all active attempts in the given slot
        if (request.getSlotId() != null) {
            var extensions = assessmentService.grantSlotTimeExtension(
                    assessmentId, request.getSlotId(), request.getExtensionMinutes(), request.getReason(), userDetails.getUsername());
            return ResponseEntity.ok(extensions.stream().map(this::toExtensionResponse).toList());
        }
        // Individual extension
        Integer resolvedUserId = request.getUserId() != null ? request.getUserId() : resolveStudentId(userDetails, null);
        TimeExtension extension = assessmentService.grantTimeExtension(
                assessmentId, resolvedUserId, request.getExtensionMinutes(), request.getReason(), userDetails.getUsername());
        return ResponseEntity.ok(toExtensionResponse(extension));
    }

    @GetMapping("/{assessmentId}/time-extensions")
    public ResponseEntity<java.util.List<TimeExtensionResponse>> getTimeExtensions(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) Integer userId,
            @RequestParam(required = false) Long slotId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        // Slot-level extension history
        if (slotId != null) {
            User caller = userRepository.findByEmail(userDetails.getUsername()).orElseThrow();
            if (caller.getRole() != User.Role.INSTRUCTOR && caller.getRole() != User.Role.ADMIN) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only instructors/admins can view slot extension history");
            }
            var extensions = assessmentService.getSlotTimeExtensions(slotId);
            return ResponseEntity.ok(extensions.stream().map(this::toExtensionResponse).toList());
        }
        // Individual extension history
        // Instructor/admin can view any student's extensions; students can only view their own
        User caller = userRepository.findByEmail(userDetails.getUsername()).orElseThrow();
        Integer resolvedUserId = (caller.getRole() == User.Role.INSTRUCTOR || caller.getRole() == User.Role.ADMIN)
                ? userId
                : resolveStudentId(userDetails, userId);
        var extensions = assessmentService.getTimeExtensions(assessmentId, resolvedUserId);
        return ResponseEntity.ok(extensions.stream().map(this::toExtensionResponse).toList());
    }

    private TimeExtensionResponse toExtensionResponse(TimeExtension e) {
        return new TimeExtensionResponse(
                e.getExtensionId(),
                e.getAttempt().getAttemptId(),
                e.getOriginalDeadline(),
                e.getExtensionMinutes(),
                e.getNewDeadline(),
                e.getReason(),
                e.getGrantedBy(),
                e.getGrantedAt(),
                e.getIsLatest(),
                e.getExtensionScope() != null ? e.getExtensionScope().name() : "INDIVIDUAL",
                null /* legacy slot removed */);
    }

    // ─── Results ──────────────────────────────────────────────────

    @GetMapping("/{assessmentId}/result")
    public ResponseEntity<AssessmentResultResponse> getResult(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) Integer userId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Integer resolvedUserId = resolveStudentId(userDetails, userId);
        return ResponseEntity.ok(assessmentService.getResult(assessmentId, resolvedUserId));
    }

    @GetMapping("/{assessmentId}/result-settings")
    public ResponseEntity<AssessmentResultSettingsResponse> getResultSettings(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return ResponseEntity.ok(assessmentService.getOwnedResultSettings(assessmentId, userDetails.getUsername()));
    }

    @PutMapping("/{assessmentId}/result-settings")
    public ResponseEntity<AssessmentResultSettingsResponse> updateResultSettings(
            @PathVariable Long assessmentId,
            @RequestBody AssessmentResultSettingsRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return ResponseEntity.ok(assessmentService.updateResultSettings(
                assessmentId, request, userDetails.getUsername()));
    }

    @PostMapping("/{assessmentId}/result/publish")
    public ResponseEntity<AssessmentResult> publishResult(
            @PathVariable Long assessmentId,
            @RequestParam Integer userId,
            @RequestParam(defaultValue = "true") Boolean published,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return ResponseEntity.ok(assessmentService.publishStudentResult(
                assessmentId, userId, published, userDetails.getUsername()));
    }

    @GetMapping("/my-results")
    public ResponseEntity<Object> getMyResults() {
        // Removed: the student "Assessment Review" section (StudentReviewPage) and its
        // only consumer of /assessments/my-results were deleted in the Manual
        // Correction redesign. Returns 404 so any stale client cannot keep polling.
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This endpoint has been removed. Use /assessments/{id}/result-status instead.");
    }

    /**
     * Lightweight student-safe result status for the completion page. Always 200 for
     * the enrolled student (even while a Manual Correction result is PENDING).
     */
    @GetMapping("/{assessmentId}/result-status")
    public ResponseEntity<StudentResultStatusResponse> getStudentResultStatus(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) Integer userId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Integer resolvedUserId = resolveStudentId(userDetails, userId);
        return ResponseEntity.ok(assessmentService.getStudentResultStatus(assessmentId, resolvedUserId));
    }

    /**
     * One-shot instructor verdict on a Manual Correction result
     * (CLEARED / NOT_CLEARED / BLOCKED). Owner-gated; INSTRUCTOR/ADMIN only.
     */
    @PostMapping("/{assessmentId}/results/{resultId}/verdict")
    public ResponseEntity<AssessmentResult> submitResultVerdict(
            @PathVariable Long assessmentId,
            @PathVariable Long resultId,
            @RequestBody ResultVerdictRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return ResponseEntity.ok(assessmentService.submitResultVerdict(
                assessmentId, resultId, request.getDecision(), request.getReason(),
                userDetails.getUsername()));
    }

    @GetMapping("/{assessmentId}/results")
    public ResponseEntity<List<com.miniprojects.learnandassessportal.dto.AssessmentResultListItem>> getAssessmentResults(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        // Section-wise summaries (overall + per-section), built by the same scorer the
        // student result and the student report use. Returning the raw result entity here
        // is what left this action with nothing per-section to display.
        return ResponseEntity.ok(assessmentService.getAssessmentResultSummaries(assessmentId, userDetails.getUsername()));
    }

    /** Read-only booked-students view for an assessment (instructor/admin, owner-gated). */
    @GetMapping("/{assessmentId}/students")
    public ResponseEntity<Map<String, Object>> getBookedStudents(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(assessmentService.getBookedStudents(assessmentId, userDetails.getUsername()));
    }

    /**
     * Cancels one student's booking (instructor/admin, owner-gated). Soft-delete: the row
     * is kept as CANCELLED, the slot seat is released, and all assessment history survives.
     */
    @PostMapping("/{assessmentId}/bookings/{bookingId}/cancel")
    public ResponseEntity<Map<String, Object>> cancelStudentBooking(
            @PathVariable Long assessmentId,
            @PathVariable Long bookingId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(bookingEngine.cancelBookingByStaff(
                assessmentId, bookingId, userDetails.getUsername()));
    }

    /**
     * Removes one student's booking (instructor/admin, owner-gated). Hard-deletes the
     * transient booking row, but is refused once the student has attempt history — cancel
     * instead — so assessment_attempts/results are never orphaned.
     */
    @DeleteMapping("/{assessmentId}/bookings/{bookingId}")
    public ResponseEntity<Map<String, Object>> removeStudentBooking(
            @PathVariable Long assessmentId,
            @PathVariable Long bookingId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(bookingEngine.removeBookingByStaff(
                assessmentId, bookingId, userDetails.getUsername()));
    }

    /**
     * CSV download of assessment results. Instructors/ADMIN (owner-gated) get
     * every result; students get only their own (studentUserId is resolved to
     * the caller, so they cannot download another student's result).
     */
    @GetMapping(value = "/{assessmentId}/results/download", produces = "text/csv")
    public ResponseEntity<String> downloadResultsCsv(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) Integer userId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        String csv = assessmentService.exportResultsCsv(assessmentId, userDetails.getUsername(), userId);
        String filename = "assessment-" + assessmentId + "-results.csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }

    @GetMapping("/{assessmentId}/report")
    public ResponseEntity<AssessmentReportResponse> getStudentReport(
            @PathVariable Long assessmentId,
            @RequestParam Integer userId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(assessmentService.getStudentReport(
                assessmentId, userId, userDetails.getUsername()));
    }

    /**
     * Per-question aggregate (cleared / not cleared / unanswered / percentage) for the
     * instructor question-wise analysis. Owner-gated, INSTRUCTOR/ADMIN only, and derived
     * from the attempt trail so it survives booking expiry or removal.
     */
    @GetMapping("/{assessmentId}/question-analysis")
    public ResponseEntity<QuestionAnalysisResponse> getQuestionAnalysis(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(assessmentService.getQuestionAnalysis(
                assessmentId, userDetails.getUsername()));
    }

    // ─── Code Review ──────────────────────────────────────────────

    @PostMapping("/review/request")
    public ResponseEntity<AssessmentResult> requestCodeReview(
            @RequestBody CodeReviewRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(
                assessmentService.submitCodeReviewRequest(
                        request.getResultId(), userDetails.getUsername(), request.getStudentComment()));
    }

    @PostMapping("/review/feedback")
    public ResponseEntity<AssessmentResult> submitFeedback(
            @RequestBody InstructorFeedbackRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(
                assessmentService.submitInstructorFeedback(
                        request.getResultId(), request.getFeedback(), userDetails.getUsername()));
    }

    @GetMapping("/review/submissions")
    public ResponseEntity<List<ReviewableSubmissionResponse>> getReviewableSubmissions(
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(assessmentService.getReviewableSubmissions(userDetails.getUsername()));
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
