package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.AssessmentStateTransition;
import com.miniprojects.learnandassessportal.model.EvaluationRubricScore;
import com.miniprojects.learnandassessportal.model.ResultCorrectionAudit;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentStateTransitionRepository;
import com.miniprojects.learnandassessportal.repository.EvaluationRubricScoreRepository;
import com.miniprojects.learnandassessportal.repository.ResultCorrectionAuditRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Traceable state-transition history, rubric-based evaluation for descriptive/short-answer
 * questions, and audited result corrections (V100).
 */
@Service
public class EvaluationAuditService {

    private final AuthorizationPolicyService authorizationPolicyService;
    private final AssessmentStateTransitionRepository transitionRepository;
    private final EvaluationRubricScoreRepository rubricScoreRepository;
    private final ResultCorrectionAuditRepository correctionAuditRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final AssessmentQuestionRepository questionRepository;
    private final AssessmentResultRepository resultRepository;
    private final UserRepository userRepository;
    private final AdminAuditRecorder adminAuditRecorder;
    private final ObjectProvider<AssessmentService> assessmentServiceProvider;

    public EvaluationAuditService(AuthorizationPolicyService authorizationPolicyService,
                                  AssessmentStateTransitionRepository transitionRepository,
                                  EvaluationRubricScoreRepository rubricScoreRepository,
                                  ResultCorrectionAuditRepository correctionAuditRepository,
                                  AssessmentAttemptRepository attemptRepository,
                                  AssessmentQuestionRepository questionRepository,
                                  AssessmentResultRepository resultRepository,
                                  UserRepository userRepository,
                                  AdminAuditRecorder adminAuditRecorder) {
        this(authorizationPolicyService, transitionRepository, rubricScoreRepository,
                correctionAuditRepository, attemptRepository, questionRepository,
                resultRepository, userRepository, adminAuditRecorder, null);
    }

    @Autowired
    public EvaluationAuditService(AuthorizationPolicyService authorizationPolicyService,
                                  AssessmentStateTransitionRepository transitionRepository,
                                  EvaluationRubricScoreRepository rubricScoreRepository,
                                  ResultCorrectionAuditRepository correctionAuditRepository,
                                  AssessmentAttemptRepository attemptRepository,
                                  AssessmentQuestionRepository questionRepository,
                                  AssessmentResultRepository resultRepository,
                                  UserRepository userRepository,
                                  AdminAuditRecorder adminAuditRecorder,
                                  ObjectProvider<AssessmentService> assessmentServiceProvider) {
        this.authorizationPolicyService = authorizationPolicyService;
        this.transitionRepository = transitionRepository;
        this.rubricScoreRepository = rubricScoreRepository;
        this.correctionAuditRepository = correctionAuditRepository;
        this.attemptRepository = attemptRepository;
        this.questionRepository = questionRepository;
        this.resultRepository = resultRepository;
        this.userRepository = userRepository;
        this.adminAuditRecorder = adminAuditRecorder;
        this.assessmentServiceProvider = assessmentServiceProvider;
    }

    @Transactional
    public void recordTransition(String entityType, Long entityId, String fromStatus,
                                 String toStatus, Integer actorId, String reason) {
        if (entityType == null || entityId == null || toStatus == null) return;
        transitionRepository.save(AssessmentStateTransition.builder()
                .entityType(entityType)
                .entityId(entityId)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .actorId(actorId)
                .reason(reason)
                .createdAt(LocalDateTime.now())
                .build());
    }

    @Transactional(readOnly = true)
    public List<AssessmentStateTransition> listTransitions(Long assessmentId, String entityType,
                                                           Long entityId, String email) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, email);
        return transitionRepository.findByEntityTypeAndEntityIdOrderByCreatedAtAsc(entityType, entityId);
    }

    @Transactional
    public EvaluationRubricScore gradeWithRubric(Long assessmentId, Long attemptId, Long questionId,
                                                 Double awardedMarks, String feedback,
                                                 String criteriaBreakdownJson, String email) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, email);
        AssessmentAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attempt not found"));
        if (attempt.getAssessment() == null || !assessmentId.equals(attempt.getAssessment().getAssessmentId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attempt does not belong to this assessment");
        }
        AssessmentQuestion question = questionRepository.findByQuestionIdAndAssessment_AssessmentId(questionId, assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found in assessment"));

        double maxMarks = question.getMarks() != null ? question.getMarks().doubleValue() : 1.0;
        if (awardedMarks == null || !Double.isFinite(awardedMarks) || awardedMarks < 0 || awardedMarks > maxMarks) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "awardedMarks must be between 0 and " + maxMarks);
        }

        Integer actorId = userRepository.findByEmail(email).map(User::getUserId).orElse(null);
        EvaluationRubricScore score = rubricScoreRepository.findByAttemptIdAndQuestionId(attemptId, questionId)
                .orElseGet(() -> EvaluationRubricScore.builder()
                        .attemptId(attemptId)
                        .questionId(questionId)
                        .maxMarks(maxMarks)
                        .build());
        score.setAwardedMarks(awardedMarks);
        score.setMaxMarks(maxMarks);
        score.setFeedback(feedback);
        score.setCriteriaBreakdownJson(criteriaBreakdownJson);
        score.setGradedBy(actorId);
        score.setGradedAt(LocalDateTime.now());

        EvaluationRubricScore saved = rubricScoreRepository.save(score);
        adminAuditRecorder.record("RUBRIC_SCORE", saved.getRubricScoreId(), "RUBRIC_GRADED",
                null, Map.of("attemptId", attemptId, "questionId", questionId, "awardedMarks", awardedMarks), null);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<EvaluationRubricScore> listRubricScores(Long assessmentId, Long attemptId, String email) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, email);
        return rubricScoreRepository.findByAttemptIdOrderByQuestionIdAsc(attemptId);
    }

    /**
     * Audited score correction: finalized results are never silently overwritten; every
     * authorized correction requires a non-blank reason and writes a permanent audit row.
     */
    @Transactional
    public ResultCorrectionAudit recordResultCorrection(Long assessmentId, Long resultId,
                                                        Double newScore, String reason, String email) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, email);
        if (reason == null || reason.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Correction reason is required");
        }
        AssessmentResult result = resultRepository.findById(resultId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Result not found"));
        if (result.getAssessment() == null || !assessmentId.equals(result.getAssessment().getAssessmentId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Result does not belong to this assessment");
        }
        double max = result.getMaxScore() != null ? result.getMaxScore() : 0.0;
        if (newScore == null || !Double.isFinite(newScore) || newScore < 0 || (max > 0 && newScore > max)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "newScore must be between 0 and " + max);
        }

        Integer actorId = userRepository.findByEmail(email).map(User::getUserId).orElse(null);
        String prev = String.valueOf(result.getTotalScore());
        result.setTotalScore(newScore);
        double pct = max > 0 ? Math.max(0.0, Math.min(100.0, (newScore / max) * 100.0))
                : (result.getPercentage() != null ? result.getPercentage() : 0.0);
        if (max > 0) {
            result.setPercentage(pct);
        }
        AssessmentService assessmentService = assessmentServiceProvider != null
                ? assessmentServiceProvider.getIfAvailable() : null;
        if (assessmentService != null) {
            assessmentService.applyManualScoreCorrection(result, newScore, pct, actorId, reason.trim());
        }
        resultRepository.save(result);

        ResultCorrectionAudit audit = correctionAuditRepository.save(ResultCorrectionAudit.builder()
                .resultId(resultId)
                .actorId(actorId)
                .reason(reason.trim())
                .previousValue(prev)
                .updatedValue(String.valueOf(newScore))
                .createdAt(LocalDateTime.now())
                .build());
        adminAuditRecorder.record("ASSESSMENT_RESULT", resultId, "RESULT_CORRECTED",
                Map.of("score", prev), Map.of("score", newScore), reason.trim());
        return audit;
    }

    @Transactional(readOnly = true)
    public List<ResultCorrectionAudit> listCorrections(Long assessmentId, Long resultId, String email) {
        authorizationPolicyService.assertAssessmentOwner(assessmentId, email);
        return correctionAuditRepository.findByResultIdOrderByCreatedAtDesc(resultId);
    }
}
