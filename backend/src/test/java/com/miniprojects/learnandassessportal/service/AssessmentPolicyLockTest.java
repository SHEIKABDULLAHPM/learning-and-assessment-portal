package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import com.miniprojects.learnandassessportal.model.StudentBooking;
import com.miniprojects.learnandassessportal.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentPolicyLockTest {

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private StudentBookingRepository studentBookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private CourseEnrollmentRepository courseEnrollmentRepository;
    @Mock private CourseLevelRepository courseLevelRepository;
    @Mock private LevelProgressRepository levelProgressRepository;

    @InjectMocks private AssessmentService assessmentService;

    @Test
    void hasCompletedAttemptReturnsTrueWhenLimitReached() {
        Assessment assessment = Assessment.builder()
                .assessmentId(100L)
                .attemptLimit(1)
                .build();
        when(assessmentRepository.findById(100L)).thenReturn(Optional.of(assessment));
        // 1 completed attempt = limit reached
        when(attemptRepository.countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
                100L, 10, AssessmentAttempt.AttemptStatus.COMPLETED)).thenReturn(1L);
        when(studentBookingRepository.countByStudent_UserIdAndAssessment_AssessmentIdAndStatus(
                10, 100L, StudentBooking.BookingStatus.EXPIRED)).thenReturn(0L);

        assertTrue(assessmentService.hasCompletedAttempt(100L, 10));
    }

    @Test
    void hasCompletedAttemptReturnsFalseWhenNoLimit() {
        Assessment assessment = Assessment.builder()
                .assessmentId(100L)
                .attemptLimit(null)
                .build();
        when(assessmentRepository.findById(100L)).thenReturn(Optional.of(assessment));

        assertFalse(assessmentService.hasCompletedAttempt(100L, 10));
    }
}
