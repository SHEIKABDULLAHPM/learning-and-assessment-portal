package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.ProctoringSession;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProctoringBrowserExitRedirectTest {

    @Mock private ProctoringSessionRepository sessionRepository;
    @Mock private UserRepository userRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;

    @InjectMocks
    private ProctoringService proctoringService;

    @Test
    void getMyExitRedirectReturnsCourseForRecentBrowserClosedTermination() {
        User student = new User();
        student.setUserId(42);
        student.setEmail("stu@test.com");
        student.setRole(User.Role.STUDENT);

        Course course = new Course();
        course.setCourseId(9);
        Assessment assessment = Assessment.builder().assessmentId(15L).course(course).build();

        ProctoringSession session = ProctoringSession.builder()
                .sessionId("sess-42")
                .student(student)
                .assessment(assessment)
                .status(ProctoringSession.SessionStatus.TERMINATED)
                .rejectionReason("BROWSER_CLOSED")
                .endedAt(LocalDateTime.now().minusMinutes(5))
                .build();

        when(userRepository.findByEmail("stu@test.com")).thenReturn(Optional.of(student));
        when(sessionRepository.findByStudent_UserIdOrderByStartedAtDesc(42)).thenReturn(List.of(session));
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(15L)).thenReturn(List.of(session));

        Map<String, Object> res = proctoringService.getMyExitRedirect("stu@test.com");
        assertEquals(true, res.get("shouldRedirectToLearn"));
        assertEquals(9, res.get("courseId"));
        assertEquals(15L, res.get("assessmentId"));
        assertTrue(proctoringService.isStudentBlockedForAssessment(15L, "stu@test.com"));
    }

    @Test
    void getMyExitRedirectClearsAfterInstructorResume() {
        User student = new User();
        student.setUserId(42);
        student.setEmail("stu@test.com");
        student.setRole(User.Role.STUDENT);

        Course course = new Course();
        course.setCourseId(9);
        Assessment assessment = Assessment.builder().assessmentId(15L).course(course).build();

        ProctoringSession session = ProctoringSession.builder()
                .sessionId("sess-42")
                .student(student)
                .assessment(assessment)
                .status(ProctoringSession.SessionStatus.TERMINATED)
                .rejectionReason("INSTRUCTOR_REJOIN_ALLOWED")
                .endedAt(LocalDateTime.now().minusMinutes(5))
                .build();

        when(userRepository.findByEmail("stu@test.com")).thenReturn(Optional.of(student));
        when(sessionRepository.findByStudent_UserIdOrderByStartedAtDesc(42)).thenReturn(List.of(session));
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(15L)).thenReturn(List.of(session));

        Map<String, Object> res = proctoringService.getMyExitRedirect("stu@test.com");
        assertEquals(false, res.get("shouldRedirectToLearn"));
        assertFalse(proctoringService.isStudentBlockedForAssessment(15L, "stu@test.com"));
    }

    @Test
    void oldAttemptTerminationDoesNotBlockNewAttempt() {
        User student = new User();
        student.setUserId(42);
        student.setEmail("stu@test.com");
        student.setRole(User.Role.STUDENT);

        Assessment assessment = Assessment.builder().assessmentId(15L).build();
        AssessmentAttempt oldAttempt = AssessmentAttempt.builder().attemptId(88L).attemptNumber(1).build();
        AssessmentAttempt newAttempt = AssessmentAttempt.builder().attemptId(91L).attemptNumber(2).build();

        ProctoringSession oldTerminated = ProctoringSession.builder()
                .sessionId("sess-old")
                .student(student)
                .assessment(assessment)
                .attempt(oldAttempt)
                .status(ProctoringSession.SessionStatus.TERMINATED)
                .rejectionReason("INACTIVITY_TIMEOUT")
                .endedAt(LocalDateTime.now().minusHours(2))
                .build();

        when(userRepository.findByEmail("stu@test.com")).thenReturn(Optional.of(student));
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(15L, 42))
                .thenReturn(Optional.of(newAttempt));
        when(sessionRepository.findByAssessment_AssessmentIdOrderByStartedAtDesc(15L))
                .thenReturn(List.of(oldTerminated));

        assertFalse(proctoringService.isStudentBlockedForAssessment(15L, "stu@test.com"));
    }
}

