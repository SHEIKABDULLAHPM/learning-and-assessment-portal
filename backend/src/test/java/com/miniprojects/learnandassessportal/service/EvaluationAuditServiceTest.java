package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.AssessmentQuestion;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.EvaluationRubricScore;
import com.miniprojects.learnandassessportal.model.ResultCorrectionAudit;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentStateTransitionRepository;
import com.miniprojects.learnandassessportal.repository.EvaluationRubricScoreRepository;
import com.miniprojects.learnandassessportal.repository.ResultCorrectionAuditRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EvaluationAuditServiceTest {

    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private AssessmentStateTransitionRepository transitionRepository;
    @Mock private EvaluationRubricScoreRepository rubricScoreRepository;
    @Mock private ResultCorrectionAuditRepository correctionAuditRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentQuestionRepository questionRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private UserRepository userRepository;
    @Mock private AdminAuditRecorder adminAuditRecorder;

    private EvaluationAuditService service;

    @BeforeEach
    void setUp() {
        service = new EvaluationAuditService(
                authorizationPolicyService, transitionRepository, rubricScoreRepository,
                correctionAuditRepository, attemptRepository, questionRepository,
                resultRepository, userRepository, adminAuditRecorder);
    }

    @Test
    @DisplayName("gradeWithRubric validates maxMarks and persists score")
    void gradeWithRubricSuccess() {
        Assessment assessment = Assessment.builder().assessmentId(1L).build();
        AssessmentAttempt attempt = AssessmentAttempt.builder().attemptId(10L).assessment(assessment).build();
        AssessmentQuestion q = AssessmentQuestion.builder().questionId(20L).marks(5).build();
        when(attemptRepository.findById(10L)).thenReturn(Optional.of(attempt));
        when(questionRepository.findByQuestionIdAndAssessment_AssessmentId(20L, 1L)).thenReturn(Optional.of(q));
        when(rubricScoreRepository.findByAttemptIdAndQuestionId(10L, 20L)).thenReturn(Optional.empty());
        when(rubricScoreRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        EvaluationRubricScore saved = service.gradeWithRubric(1L, 10L, 20L, 4.5, "Good structure", "{}", "inst@test.com");
        assertThat(saved.getAwardedMarks()).isEqualTo(4.5);
        assertThat(saved.getMaxMarks()).isEqualTo(5.0);
    }

    @Test
    @DisplayName("recordResultCorrection requires reason and writes audit row")
    void resultCorrectionRequiresReasonAndAudits() {
        Assessment assessment = Assessment.builder().assessmentId(1L).build();
        AssessmentResult result = AssessmentResult.builder()
                .resultId(50L).assessment(assessment).totalScore(60.0).maxScore(100.0).build();
        when(resultRepository.findById(50L)).thenReturn(Optional.of(result));
        when(correctionAuditRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> service.recordResultCorrection(1L, 50L, 70.0, "  ", "inst@test.com"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        ResultCorrectionAudit audit = service.recordResultCorrection(
                1L, 50L, 75.0, "Re-evaluated Q3 rubric", "inst@test.com");
        assertThat(audit.getPreviousValue()).isEqualTo("60.0");
        assertThat(audit.getUpdatedValue()).isEqualTo("75.0");
        assertThat(result.getTotalScore()).isEqualTo(75.0);
        verify(resultRepository).save(result);

        assertThatThrownBy(() -> service.recordResultCorrection(1L, 50L, Double.NaN, "Bad float", "inst@test.com"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
