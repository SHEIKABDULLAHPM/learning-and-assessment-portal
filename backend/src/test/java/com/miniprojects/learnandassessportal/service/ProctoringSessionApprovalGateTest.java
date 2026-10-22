package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The ATTENDANCE roll call is the single launch authority.
 *
 * <p>The separate instructor approval of a proctoring session was removed: a
 * session is created in the "setup complete, ready to launch" state
 * ({@code SessionStatus.APPROVED}) and the student's eligibility to launch is
 * decided solely by {@code AssessmentAttendanceService.assertPresentForLaunch}.
 *
 * <p>These tests pin that separation:</p>
 * <ul>
 *   <li>a session carries NO approval record and still reaches the attendance
 *       gate — there is no second authorisation to wait for,</li>
 *   <li>{@code startExamSession} refuses a seat that is not PRESENT (never
 *       marked, or marked ABSENT),</li>
 *   <li>a mark flipped to ABSENT after setup still blocks the launch,</li>
 *   <li>ownership is checked before the attendance service is consulted.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProctoringSessionApprovalGateTest {

    private static final String SESSION_ID = "sess-gate-1";
    private static final Long ASSESSMENT_ID = 6098L;
    private static final Integer STUDENT_ID = 46;
    private static final String STUDENT_EMAIL = "student@example.com";
    private static final String INSTRUCTOR_EMAIL = "owner@example.com";

    @Mock private ProctoringSessionRepository sessionRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;
    @Mock private AssessmentAttendanceService assessmentAttendanceService;

    @InjectMocks private ProctoringService service;

    private User instructor;
    private User student;
    private Assessment assessment;

    @BeforeEach
    void setUp() {
        instructor = User.builder().userId(2).email(INSTRUCTOR_EMAIL).fullName("Owner")
                .role(User.Role.INSTRUCTOR).build();
        student = User.builder().userId(STUDENT_ID).email(STUDENT_EMAIL).fullName("Sita")
                .role(User.Role.STUDENT).build();
        assessment = Assessment.builder().assessmentId(ASSESSMENT_ID).title("Final")
                .instructor(instructor).build();

        lenient().when(userRepository.findByEmail(INSTRUCTOR_EMAIL)).thenReturn(Optional.of(instructor));
    }

    /**
     * A session in the "setup complete, ready to launch" state. It carries NO
     * approval record at all — the approval state machine no longer exists.
     */
    private ProctoringSession setupCompleteSession() {
        return ProctoringSession.builder()
                .sessionId(SESSION_ID)
                .assessment(assessment)
                .student(student)
                .status(ProctoringSession.SessionStatus.APPROVED)
                .build();
    }

    @Test
    void aSessionWithNoApprovalRecordStillReachesTheAttendanceGate() {
        ProctoringSession session = setupCompleteSession();
        when(sessionRepository.findBySessionId(SESSION_ID)).thenReturn(Optional.of(session));
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Attendance pending"))
                .when(assessmentAttendanceService).assertPresentForLaunch(anyLong(), anyInt());

        // There is no separate instructor approval to satisfy: the launch goes
        // straight to the attendance check, which is the only gate.
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.startExamSession(SESSION_ID, STUDENT_EMAIL));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(assessmentAttendanceService).assertPresentForLaunch(ASSESSMENT_ID, STUDENT_ID);
        verify(sessionRepository, never()).save(org.mockito.ArgumentMatchers.any(ProctoringSession.class));
    }

    @Test
    void startExamRefusesAfterPresentFlippedToAbsent() {
        ProctoringSession session = setupCompleteSession();
        when(sessionRepository.findBySessionId(SESSION_ID)).thenReturn(Optional.of(session));
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Attendance pending"))
                .when(assessmentAttendanceService).assertPresentForLaunch(anyLong(), anyInt());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.startExamSession(SESSION_ID, STUDENT_EMAIL));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertEquals(ProctoringSession.SessionStatus.APPROVED, session.getStatus());
        assertTrue(session.getSessionTokenHash() == null, "no token may be minted for a refused start");
        verify(sessionRepository, never()).save(org.mockito.ArgumentMatchers.any(ProctoringSession.class));
    }

    @Test
    void startExamRefusesStudentMismatchBeforeAttendanceCheck() {
        ProctoringSession session = setupCompleteSession();
        when(sessionRepository.findBySessionId(SESSION_ID)).thenReturn(Optional.of(session));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.startExamSession(SESSION_ID, "someone.else@example.com"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        // Ownership is checked first, so the attendance service is never even consulted.
        verify(assessmentAttendanceService, never()).assertPresentForLaunch(anyLong(), anyInt());
    }

    @Test
    void thereIsNoSeparateInstructorApprovalEndpoint() {
        // The approval surface is gone: no approve/pending methods exist on the
        // service any more, so there is no second launch authorisation to wait
        // for and no second place where eligibility is decided.
        boolean hasApprove = false;
        boolean hasPending = false;
        for (java.lang.reflect.Method m : ProctoringService.class.getDeclaredMethods()) {
            if ("approveSession".equals(m.getName())) hasApprove = true;
            if ("getPendingSessions".equals(m.getName())) hasPending = true;
        }
        assertTrue(!hasApprove, "approveSession must be gone");
        assertTrue(!hasPending, "getPendingSessions must be gone");
    }
}
