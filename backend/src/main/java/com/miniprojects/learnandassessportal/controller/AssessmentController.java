package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.AssessmentService;
import com.miniprojects.learnandassessportal.service.AssessmentQuestionUploadService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/assessments")
public class AssessmentController {

    @Autowired
    private AssessmentService assessmentService;

    @Autowired
    private AssessmentQuestionUploadService assessmentQuestionUploadService;

    @Autowired
    private UserRepository userRepository;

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
    public ResponseEntity<ProctoringPolicy> getProctoringPolicy(@PathVariable Long assessmentId) {
        return ResponseEntity.ok(assessmentService.getOrCreateProctoringPolicy(assessmentId));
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
    public ResponseEntity<Map<String, Object>> previewProctoringPolicy(@PathVariable Long assessmentId) {
        return ResponseEntity.ok(assessmentService.previewProctoringPolicy(assessmentId));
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
    public ResponseEntity<List<AssessmentQuestion>> getQuestions(@PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(assessmentService.getQuestions(assessmentId, userDetails.getUsername()));
    }

    @DeleteMapping("/questions/{questionId}")
    public ResponseEntity<?> deleteQuestion(
            @PathVariable Long questionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        assessmentService.deleteQuestion(questionId, userDetails.getUsername());
        return ResponseEntity.ok(Map.of("message", "Question deleted successfully"));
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

    @GetMapping(value = "/questions/template-csv", produces = "text/csv")
    public ResponseEntity<String> downloadAssessmentTemplateCsv() {
        String csv = assessmentQuestionUploadService.getTemplateCsv();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=assessment_questions_template.csv")
                .contentType(new MediaType("text", "csv"))
                .body(csv);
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

    // ─── Slot Booking (Student) ───────────────────────────────────

    @PostMapping("/{assessmentId}/book")
    public ResponseEntity<AssessmentSlot> bookSlot(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) Integer userId,
            @RequestBody AssessmentSlotRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        Integer resolvedUserId = resolveStudentId(userDetails, userId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(assessmentService.bookSlot(assessmentId, resolvedUserId, request));
    }

    @GetMapping("/{assessmentId}/slot-schedule")
    public ResponseEntity<List<Map<String, Object>>> getSlotSchedule(@PathVariable Long assessmentId) {
        return ResponseEntity.ok(assessmentService.getSlotSchedule(assessmentId));
    }

    @GetMapping("/my-slots")
    public ResponseEntity<List<AssessmentSlot>> getMySlots(
            @RequestParam(required = false) Integer userId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Integer resolvedUserId = resolveStudentId(userDetails, userId);
        return ResponseEntity.ok(assessmentService.getStudentSlots(resolvedUserId));
    }

    @GetMapping("/{assessmentId}/slots")
    public ResponseEntity<List<AssessmentSlot>> getAssessmentSlots(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate slotDate,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return ResponseEntity.ok(assessmentService.getAssessmentSlots(
                assessmentId, search, status, slotDate, userDetails.getUsername()));
    }

    @PostMapping("/{assessmentId}/slots")
    public ResponseEntity<AssessmentSlot> createAssessmentSlot(
            @PathVariable Long assessmentId,
            @RequestBody AssessmentSlotRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(assessmentService.createSlotBookingByInstructor(assessmentId, request, userDetails.getUsername()));
    }

    @PutMapping("/slots/{slotId}")
    public ResponseEntity<AssessmentSlot> updateAssessmentSlot(
            @PathVariable Long slotId,
            @RequestBody AssessmentSlotRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        return ResponseEntity.ok(assessmentService.updateAssessmentSlot(slotId, request, userDetails.getUsername()));
    }

    @DeleteMapping("/slots/{slotId}")
    public ResponseEntity<?> deleteAssessmentSlot(
            @PathVariable Long slotId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        assessmentService.deleteAssessmentSlot(slotId, userDetails.getUsername());
        return ResponseEntity.ok(Map.of("message", "Slot booking deleted successfully"));
    }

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

    // ─── Finish Assessment (Student) ──────────────────────────────

    @PostMapping("/{assessmentId}/finish")
    public ResponseEntity<AssessmentResultResponse> finishAssessment(
            @PathVariable Long assessmentId,
            @RequestParam(required = false) Integer userId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Integer resolvedUserId = resolveStudentId(userDetails, userId);
        return ResponseEntity.ok(assessmentService.finishAssessment(assessmentId, resolvedUserId));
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
    public ResponseEntity<List<AssessmentResult>> getMyResults(
            @RequestParam(required = false) Integer userId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Integer resolvedUserId = resolveStudentId(userDetails, userId);
        return ResponseEntity.ok(assessmentService.getStudentResults(resolvedUserId));
    }

    @GetMapping("/{assessmentId}/results")
    public ResponseEntity<List<AssessmentResult>> getAssessmentResults(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(assessmentService.getAssessmentResults(assessmentId, userDetails.getUsername()));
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
    public ResponseEntity<List<AssessmentResult>> getReviewableSubmissions(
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
