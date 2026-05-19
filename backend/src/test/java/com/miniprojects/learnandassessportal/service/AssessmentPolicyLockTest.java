package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.ProctoringPolicyRequest;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.ProctoringPolicy;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentQuestionRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSlotRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringPolicyRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentPolicyLockTest {

    @Mock
    private AssessmentRepository assessmentRepository;
    @Mock
    private AssessmentQuestionRepository questionRepository;
    @Mock
    private AssessmentSlotRepository slotRepository;
    @Mock
    private AssessmentSubmissionRepository submissionRepository;
    @Mock
    private AssessmentResultRepository resultRepository;
    @Mock
    private CourseRepository courseRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ProctoringPolicyRepository proctoringPolicyRepository;
    @Mock
    private ProctoringSessionRepository proctoringSessionRepository;
    @Mock
    private JDoodleService jdoodleService;
    @Mock
    private SimpMessagingTemplate messagingTemplate;
    @Mock
    private AuthorizationPolicyService authorizationPolicyService;
    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private AssessmentService assessmentService;

    @Test
    void updatePolicyShouldBeLockedWhenSessionIsActive() {
        Assessment assessment = assessment(1001L, "instructor@example.com");
        ProctoringPolicy policy = policyFor(assessment);

        when(assessmentRepository.findById(assessment.getAssessmentId())).thenReturn(Optional.of(assessment));
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(assessment.getAssessmentId())).thenReturn(Optional.of(policy));
        when(proctoringSessionRepository.existsByAssessment_AssessmentIdAndStatusIn(
                assessment.getAssessmentId(),
                List.of(
                        ProctoringSession.SessionStatus.PENDING_APPROVAL,
                        ProctoringSession.SessionStatus.APPROVED,
                        ProctoringSession.SessionStatus.IN_PROGRESS,
                        ProctoringSession.SessionStatus.RECONNECTED
                )
        )).thenReturn(true);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> assessmentService.updateProctoringPolicy(
                        assessment.getAssessmentId(),
                        new ProctoringPolicyRequest(),
                        "instructor@example.com"
                )
        );

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void policyStateShouldReturnLockedWhenSessionIsActive() {
        Assessment assessment = assessment(1002L, "instructor@example.com");
        ProctoringPolicy policy = policyFor(assessment);

        when(assessmentRepository.findById(assessment.getAssessmentId())).thenReturn(Optional.of(assessment));
        when(proctoringPolicyRepository.findByAssessment_AssessmentId(assessment.getAssessmentId())).thenReturn(Optional.of(policy));
        when(proctoringSessionRepository.existsByAssessment_AssessmentIdAndStatusIn(
                assessment.getAssessmentId(),
                List.of(
                        ProctoringSession.SessionStatus.PENDING_APPROVAL,
                        ProctoringSession.SessionStatus.APPROVED,
                        ProctoringSession.SessionStatus.IN_PROGRESS,
                        ProctoringSession.SessionStatus.RECONNECTED
                )
        )).thenReturn(true);

        Map<String, Object> state = assessmentService.getProctoringPolicyState(
                assessment.getAssessmentId(),
                "instructor@example.com"
        );

        assertFalse(Boolean.TRUE.equals(state.get("editable")));
        assertEquals("LOCKED", state.get("status"));
    }

    private static Assessment assessment(Long assessmentId, String instructorEmail) {
        User instructor = new User();
        instructor.setEmail(instructorEmail);

        Assessment assessment = new Assessment();
        assessment.setAssessmentId(assessmentId);
        assessment.setInstructor(instructor);
        return assessment;
    }

    private static ProctoringPolicy policyFor(Assessment assessment) {
        ProctoringPolicy policy = new ProctoringPolicy();
        policy.setAssessment(assessment);
        policy.setPolicyVersion(1);
        return policy;
    }
}
