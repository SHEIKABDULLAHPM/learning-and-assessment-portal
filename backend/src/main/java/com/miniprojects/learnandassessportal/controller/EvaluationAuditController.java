package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.AssessmentStateTransition;
import com.miniprojects.learnandassessportal.model.EvaluationRubricScore;
import com.miniprojects.learnandassessportal.model.ResultCorrectionAudit;
import com.miniprojects.learnandassessportal.service.EvaluationAuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/instructor/assessments/{assessmentId}")
@RequiredArgsConstructor
public class EvaluationAuditController {

    private final EvaluationAuditService evaluationAuditService;

    @GetMapping("/transitions/{entityType}/{entityId}")
    public List<AssessmentStateTransition> getTransitions(
            @PathVariable Long assessmentId,
            @PathVariable String entityType,
            @PathVariable Long entityId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return evaluationAuditService.listTransitions(assessmentId, entityType, entityId, email(userDetails));
    }

    @GetMapping("/attempts/{attemptId}/rubric-scores")
    public List<EvaluationRubricScore> getRubricScores(
            @PathVariable Long assessmentId,
            @PathVariable Long attemptId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return evaluationAuditService.listRubricScores(assessmentId, attemptId, email(userDetails));
    }

    @PutMapping("/attempts/{attemptId}/questions/{questionId}/rubric-score")
    public EvaluationRubricScore gradeWithRubric(
            @PathVariable Long assessmentId,
            @PathVariable Long attemptId,
            @PathVariable Long questionId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        Double awarded = body != null && body.get("awardedMarks") != null
                ? Double.valueOf(String.valueOf(body.get("awardedMarks"))) : null;
        String feedback = body != null && body.get("feedback") != null
                ? String.valueOf(body.get("feedback")) : null;
        String breakdown = body != null && body.get("criteriaBreakdownJson") != null
                ? String.valueOf(body.get("criteriaBreakdownJson")) : null;
        return evaluationAuditService.gradeWithRubric(
                assessmentId, attemptId, questionId, awarded, feedback, breakdown, email(userDetails));
    }

    @PostMapping("/results/{resultId}/correction")
    public ResultCorrectionAudit correctResult(
            @PathVariable Long assessmentId,
            @PathVariable Long resultId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        Double newScore = body != null && body.get("newScore") != null
                ? Double.valueOf(String.valueOf(body.get("newScore"))) : null;
        String reason = body != null && body.get("reason") != null
                ? String.valueOf(body.get("reason")) : null;
        return evaluationAuditService.recordResultCorrection(
                assessmentId, resultId, newScore, reason, email(userDetails));
    }

    @GetMapping("/results/{resultId}/corrections")
    public List<ResultCorrectionAudit> getCorrections(
            @PathVariable Long assessmentId,
            @PathVariable Long resultId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return evaluationAuditService.listCorrections(assessmentId, resultId, email(userDetails));
    }

    private static String email(UserDetails userDetails) {
        return userDetails == null ? null : userDetails.getUsername();
    }
}

