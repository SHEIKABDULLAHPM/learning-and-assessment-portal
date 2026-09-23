package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.LevelProgressRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentAttemptLifecycleTest {

    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private UserRepository userRepository;
    @Mock private CourseEnrollmentRepository courseEnrollmentRepository;
    @Mock private CourseLevelRepository courseLevelRepository;
    @Mock private LevelProgressRepository levelProgressRepository;

    @InjectMocks private AssessmentService assessmentService;

    @Test
    void attemptsUsedCountsFinishedAttemptsPlusExpiredNoShows() {
        Long testAssessmentId = 101L;
        Integer testStudentId = 7;
        when(attemptRepository.countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
                testAssessmentId, testStudentId, AssessmentAttempt.AttemptStatus.COMPLETED)).thenReturn(2L);
        when(studentBookingRepository.countByStudent_UserIdAndAssessment_AssessmentIdAndStatus(
                testStudentId, testAssessmentId, StudentBooking.BookingStatus.EXPIRED)).thenReturn(1L);

        assertEquals(3L, assessmentService.attemptsUsedForLimit(testAssessmentId, testStudentId));
    }

    @Test
    void attemptsUsedIsZeroWithoutFinishedOrNoShowAttempts() {
        Long testAssessmentId = 102L;
        Integer testStudentId = 8;
        when(attemptRepository.countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
                testAssessmentId, testStudentId, AssessmentAttempt.AttemptStatus.COMPLETED)).thenReturn(0L);
        when(studentBookingRepository.countByStudent_UserIdAndAssessment_AssessmentIdAndStatus(
                testStudentId, testAssessmentId, StudentBooking.BookingStatus.EXPIRED)).thenReturn(0L);

        assertEquals(0L, assessmentService.attemptsUsedForLimit(testAssessmentId, testStudentId));
    }

    @Test
    void terminalAttemptIsNotStartable() {
        AssessmentAttempt invalidated = attempt(15, AssessmentAttempt.AttemptStatus.INVALIDATED);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                invalidated.getAssessment().getAssessmentId(), invalidated.getStudent().getUserId()))
                .thenReturn(Optional.of(invalidated));

        assertNull(assessmentService.resolveStartableAttempt(
                invalidated.getAssessment().getAssessmentId(), invalidated.getStudent().getUserId(), null));
    }

    @Test
    void inProgressAttemptRemainsStartable() {
        AssessmentAttempt inProgress = attempt(16, AssessmentAttempt.AttemptStatus.IN_PROGRESS);
        when(attemptRepository.findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
                inProgress.getAssessment().getAssessmentId(), inProgress.getStudent().getUserId()))
                .thenReturn(Optional.of(inProgress));

        assertSame(inProgress, assessmentService.resolveStartableAttempt(
                inProgress.getAssessment().getAssessmentId(), inProgress.getStudent().getUserId(), null));
    }

    // ─── helpers ──────────────────────────────────────────────────

    private static Assessment assessment(Long assessmentId) {
        return Assessment.builder().assessmentId(assessmentId).build();
    }

    private static User student(Integer userId) {
        return User.builder().userId(userId).build();
    }

    private static AssessmentAttempt attempt(long attemptId, AssessmentAttempt.AttemptStatus status) {
        return AssessmentAttempt.builder()
                .attemptId(attemptId)
                .assessment(assessment(301L))
                .student(student(5))
                .attemptNumber((int) attemptId)
                .status(status)
                .build();
    }
}
