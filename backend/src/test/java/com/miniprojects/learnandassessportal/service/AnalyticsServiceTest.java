package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.CourseEnrollment;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentBlueprintRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.ProgramOutcomeRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AnalyticsServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private CourseEnrollmentRepository enrollmentRepository;
    @Mock private AssessmentRepository assessmentRepository;
    @Mock private AssessmentResultRepository resultRepository;
    @Mock private AssessmentBlueprintRepository blueprintRepository;
    @Mock private BookingSlotRepository bookingSlotRepository;
    @Mock private ProgramOutcomeRepository programOutcomeRepository;

    private AnalyticsService service;

    @BeforeEach
    void setUp() {
        service = new AnalyticsService(
                userRepository, courseRepository, enrollmentRepository, assessmentRepository,
                resultRepository, blueprintRepository, bookingSlotRepository, programOutcomeRepository);
    }

    @Test
    @DisplayName("getStudentOverview hides pending percentage and computes average over published results")
    void studentOverviewHidesPendingPercentage() {
        User student = new User();
        student.setUserId(7);
        student.setEmail("stu@test.com");
        when(userRepository.findByEmail("stu@test.com")).thenReturn(Optional.of(student));
        when(enrollmentRepository.findByStudent_UserId(7)).thenReturn(List.of(new CourseEnrollment()));

        Assessment a1 = Assessment.builder().assessmentId(1L).title("Java Mid").build();
        AssessmentResult cleared = AssessmentResult.builder()
                .assessment(a1).finalStatus(AssessmentResult.FinalStatus.CLEARED).percentage(80.0).build();
        AssessmentResult pending = AssessmentResult.builder()
                .assessment(a1).finalStatus(AssessmentResult.FinalStatus.PENDING).percentage(95.0).build();
        when(resultRepository.findByStudent_UserIdOrderByCompletedAtDesc(7)).thenReturn(List.of(cleared, pending));

        Map<String, Object> out = service.getStudentOverview("stu@test.com");
        assertThat(out.get("enrolledCourses")).isEqualTo(1);
        assertThat(out.get("clearedAssessments")).isEqualTo(1L);
        assertThat(out.get("pendingAssessments")).isEqualTo(1L);
        assertThat(out.get("averagePercentage")).isEqualTo(80.0);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> recent = (List<Map<String, Object>>) out.get("recentResults");
        assertThat(recent.get(1).get("percentage")).isNull();
    }
}
