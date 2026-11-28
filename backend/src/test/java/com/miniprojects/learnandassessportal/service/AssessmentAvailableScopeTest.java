package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

/**
 * {@code GET /api/assessments/available} must answer for the CALLER.
 *
 * <p>Regression guard: it returned every {@code SCHEDULED} assessment on the platform to
 * any authenticated user, so a student could read the title, description, course, level
 * and schedule of other cohorts' papers. Answer keys and hidden test cases were already
 * stripped ({@link AssessmentService#stripHiddenTestCases(List)}), so this was metadata
 * disclosure only — narrowed here to the student's own enrolled courses, with the
 * platform-wide operational view kept for staff.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentAvailableScopeTest {

    private static final String STUDENT_EMAIL = "student@example.com";
    private static final String INSTRUCTOR_EMAIL = "instructor@example.com";
    private static final Integer MY_COURSE = 20;
    private static final Integer OTHER_COURSE = 21;

    @Mock private AssessmentRepository assessmentRepository;
    @Mock private CourseEnrollmentRepository courseEnrollmentRepository;
    @Mock private AuthorizationPolicyService authorizationPolicyService;

    @InjectMocks private AssessmentService service;

    private Assessment mine;
    private Assessment foreign;

    @BeforeEach
    void setUp() {
        mine = assessment(1L, "My course final", MY_COURSE);
        foreign = assessment(2L, "Another cohort's final", OTHER_COURSE);
        when(assessmentRepository.findByStatusOrderByScheduledAtAsc(Assessment.AssessmentStatus.SCHEDULED))
                .thenReturn(List.of(mine, foreign));
    }

    private Assessment assessment(Long id, String title, Integer courseId) {
        Course course = new Course();
        course.setCourseId(courseId);
        course.setTitle("Course " + courseId);
        return Assessment.builder()
                .assessmentId(id).title(title).course(course)
                .status(Assessment.AssessmentStatus.SCHEDULED)
                .durationMinutes(60).passMarks(50).attemptLimit(3)
                .resultVisibility(Assessment.ResultVisibility.IMMEDIATE)
                .build();
    }

    private User user(String email, User.Role role) {
        return User.builder().userId(role == User.Role.STUDENT ? 501 : 2).email(email).role(role).build();
    }

    @Test
    void aStudentOnlySeesAssessmentsOfEnrolledCourses() {
        when(authorizationPolicyService.requireUser(STUDENT_EMAIL))
                .thenReturn(user(STUDENT_EMAIL, User.Role.STUDENT));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(MY_COURSE, 501))
                .thenReturn(true);
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(OTHER_COURSE, 501))
                .thenReturn(false);

        List<Assessment> visible = service.getAvailableAssessments(STUDENT_EMAIL);

        assertEquals(1, visible.size());
        assertEquals(1L, visible.get(0).getAssessmentId());
    }

    @Test
    void staffKeepThePlatformWideView() {
        when(authorizationPolicyService.requireUser(INSTRUCTOR_EMAIL))
                .thenReturn(user(INSTRUCTOR_EMAIL, User.Role.INSTRUCTOR));

        List<Assessment> visible = service.getAvailableAssessments(INSTRUCTOR_EMAIL);

        assertEquals(2, visible.size());
        assertTrue(visible.stream().anyMatch(a -> a.getAssessmentId().equals(2L)));
    }

    @Test
    void anAssessmentWithoutACourseIsNotAdvertisedToStudents() {
        Assessment orphan = Assessment.builder()
                .assessmentId(3L).title("Unlinked paper")
                .status(Assessment.AssessmentStatus.SCHEDULED)
                .durationMinutes(60).passMarks(50).attemptLimit(3)
                .resultVisibility(Assessment.ResultVisibility.IMMEDIATE)
                .build();
        when(assessmentRepository.findByStatusOrderByScheduledAtAsc(Assessment.AssessmentStatus.SCHEDULED))
                .thenReturn(List.of(orphan));
        when(authorizationPolicyService.requireUser(STUDENT_EMAIL))
                .thenReturn(user(STUDENT_EMAIL, User.Role.STUDENT));
        when(courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(anyInt(), anyInt()))
                .thenReturn(true);

        assertTrue(service.getAvailableAssessments(STUDENT_EMAIL).isEmpty());
    }
}
