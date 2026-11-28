package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.obe.BlueprintComplianceResponse;
import com.miniprojects.learnandassessportal.dto.obe.BlueprintResponse;
import com.miniprojects.learnandassessportal.dto.obe.BlueprintSaveRequest;
import com.miniprojects.learnandassessportal.dto.obe.BlueprintValidationResponse;
import com.miniprojects.learnandassessportal.dto.obe.ObeAttainmentPayload;
import com.miniprojects.learnandassessportal.dto.obe.QuestionObjectiveResponse;
import com.miniprojects.learnandassessportal.dto.obe.QuestionObjectiveSetRequest;
import com.miniprojects.learnandassessportal.service.AssessmentObeAttainmentService;
import com.miniprojects.learnandassessportal.service.AssessmentObeManagementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Phase 5 and Phase 6 instructor OBE administration for a single owned assessment:
 * question&nbsp;→&nbsp;learning-objective tagging and the versioned blueprint.
 *
 * <p>The URL layer already restricts {@code /api/instructor/**} to
 * INSTRUCTOR/ADMIN; ownership of the specific assessment is enforced inside the
 * service via {@code assertAssessmentOwner}, so an instructor cannot read or write
 * another instructor's tags or blueprint by guessing an assessment id.</p>
 *
 * <p>Every response is a scalar DTO. Blueprints only ever influence question
 * <em>selection</em> while {@code ACTIVE}, so a paper with no active blueprint keeps
 * the exact legacy draw.</p>
 */
@RestController
@RequestMapping("/api/instructor/assessments/{assessmentId}/obe")
@RequiredArgsConstructor
public class AssessmentObeController {

    private final AssessmentObeManagementService assessmentObeManagementService;
    private final AssessmentObeAttainmentService assessmentObeAttainmentService;

    // ── Phase 5: question → learning objective tagging ───────────────────────

    /** Every tag of every question in the assessment, in one response. */
    @GetMapping("/questions/objectives")
    public List<QuestionObjectiveResponse> listAssessmentQuestionObjectives(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeManagementService.listAssessmentQuestionObjectives(
                assessmentId, email(userDetails));
    }

    @GetMapping("/questions/{questionId}/objectives")
    public List<QuestionObjectiveResponse> listQuestionObjectives(
            @PathVariable Long assessmentId,
            @PathVariable Long questionId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeManagementService.listQuestionObjectives(
                assessmentId, questionId, email(userDetails));
    }

    /** Complete-set replacement: the submitted list becomes the question's full tag set. */
    @PutMapping("/questions/{questionId}/objectives")
    public List<QuestionObjectiveResponse> replaceQuestionObjectives(
            @PathVariable Long assessmentId,
            @PathVariable Long questionId,
            @Valid @RequestBody QuestionObjectiveSetRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeManagementService.replaceQuestionObjectives(
                assessmentId, questionId, request, email(userDetails));
    }

    // ── Phase 6: blueprint ───────────────────────────────────────────────────

    @GetMapping("/blueprints")
    public List<BlueprintResponse> listBlueprints(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeManagementService.listBlueprints(assessmentId, email(userDetails));
    }

    /** 204 when the paper has no active blueprint, i.e. the draw is the legacy draw. */
    @GetMapping("/blueprints/active")
    public ResponseEntity<BlueprintResponse> getActiveBlueprint(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        BlueprintResponse active = assessmentObeManagementService.getActiveBlueprint(
                assessmentId, email(userDetails));
        return active == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(active);
    }

    @GetMapping("/blueprints/{blueprintId}")
    public BlueprintResponse getBlueprint(
            @PathVariable Long assessmentId,
            @PathVariable Long blueprintId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeManagementService.getBlueprint(assessmentId, blueprintId, email(userDetails));
    }

    @PostMapping("/blueprints")
    public ResponseEntity<BlueprintResponse> createBlueprint(
            @PathVariable Long assessmentId,
            @Valid @RequestBody BlueprintSaveRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(assessmentObeManagementService.createBlueprint(
                        assessmentId, request, email(userDetails)));
    }

    @PutMapping("/blueprints/{blueprintId}")
    public BlueprintResponse updateBlueprint(
            @PathVariable Long assessmentId,
            @PathVariable Long blueprintId,
            @Valid @RequestBody BlueprintSaveRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeManagementService.updateBlueprint(
                assessmentId, blueprintId, request, email(userDetails));
    }

    @DeleteMapping("/blueprints/{blueprintId}")
    public ResponseEntity<Map<String, Object>> deleteBlueprint(
            @PathVariable Long assessmentId,
            @PathVariable Long blueprintId,
            @AuthenticationPrincipal UserDetails userDetails) {
        assessmentObeManagementService.deleteBlueprint(assessmentId, blueprintId, email(userDetails));
        return ResponseEntity.ok(Map.of("message", "Blueprint draft deleted successfully"));
    }

    /** Validates a payload without writing anything, so the editor can pre-flight a save. */
    @PostMapping("/blueprints/validate")
    public BlueprintValidationResponse validatePayload(
            @PathVariable Long assessmentId,
            @Valid @RequestBody BlueprintSaveRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeManagementService.validatePayload(assessmentId, request, email(userDetails));
    }

    @GetMapping("/blueprints/{blueprintId}/validate")
    public BlueprintValidationResponse validateBlueprint(
            @PathVariable Long assessmentId,
            @PathVariable Long blueprintId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeManagementService.validateBlueprint(
                assessmentId, blueprintId, email(userDetails));
    }

    /** Makes this blueprint the single ACTIVE one; any other active blueprint is archived. */
    @PostMapping("/blueprints/{blueprintId}/activate")
    public BlueprintResponse activateBlueprint(
            @PathVariable Long assessmentId,
            @PathVariable Long blueprintId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeManagementService.activateBlueprint(
                assessmentId, blueprintId, email(userDetails));
    }

    @PostMapping("/blueprints/{blueprintId}/archive")
    public BlueprintResponse archiveBlueprint(
            @PathVariable Long assessmentId,
            @PathVariable Long blueprintId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeManagementService.archiveBlueprint(
                assessmentId, blueprintId, email(userDetails));
    }

    // ── Phase 7: attainment + coverage reporting ─────────────────────────────

    /**
     * Frozen attainment for one graded attempt. Owner-gated, and answered from the
     * snapshot written at grading time — never re-derived from today's taxonomy.
     * {@code resultId} is optional; the attempt id alone is normally enough.
     */
    @GetMapping("/attainment/attempts/{attemptId}")
    public ObeAttainmentPayload getAttemptAttainment(
            @PathVariable Long assessmentId,
            @PathVariable Long attemptId,
            @RequestParam(required = false) Long resultId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeAttainmentService.getAttemptAttainment(
                assessmentId, attemptId, resultId, email(userDetails));
    }

    /**
     * Cohort attainment: the per-outcome totals of every frozen attempt snapshot.
     * Historical rows are never recomputed, so a later re-tag cannot move them.
     */
    @GetMapping("/attainment")
    public ObeAttainmentPayload getAssessmentAttainment(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeAttainmentService.getAssessmentAttainment(
                assessmentId, email(userDetails));
    }

    /**
     * Blueprint coverage of the current bank. Deliberately live rather than frozen:
     * it answers "can this paper be assembled as designed right now?".
     */
    @GetMapping("/compliance")
    public BlueprintComplianceResponse getCompliance(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return assessmentObeAttainmentService.getCompliance(assessmentId, email(userDetails));
    }

    private static String email(UserDetails userDetails) {
        return userDetails == null ? null : userDetails.getUsername();
    }
}
