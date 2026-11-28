package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/instructor")
@RequiredArgsConstructor
public class InstructorController {

    private final CourseRepository courseRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentResultRepository assessmentResultRepository;
    private final ProctoringViolationRepository proctoringViolationRepository;

    /**
     * Live counts for the instructor dashboard.
     *
     * <p>Every figure is one aggregate query. The previous implementation loaded every
     * enrolment, every assessment, every result and every violation into memory just to
     * call {@code .count()} on the streams — an instructor with a full cohort transferred
     * the whole result/violation history on each dashboard refresh.</p>
     */
    @GetMapping("/dashboard/stats")
    public Map<String, Object> getInstructorDashboardStats(
            @AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails) {
        String email = userDetails.getUsername();
        List<Integer> courseIds = courseRepository.findByInstructor_Email(email).stream()
                .map(Course::getCourseId)
                .toList();

        long totalEnrollments = courseIds.isEmpty()
                ? 0
                : courseEnrollmentRepository.countByCourseIds(courseIds);
        long totalStudents = courseIds.isEmpty()
                ? 0
                : courseEnrollmentRepository.countDistinctStudentsByCourseIds(courseIds);

        return Map.of(
            "totalCourses", (long) courseIds.size(),
            "totalStudents", totalStudents,
            "totalEnrollments", totalEnrollments,
            "totalAssessments", assessmentRepository.countByInstructor_EmailAndLevelIsNotNull(email),
            "totalResults", assessmentResultRepository
                    .countByAssessment_Instructor_EmailAndAssessment_LevelIsNotNull(email),
            "totalViolations", proctoringViolationRepository
                    .countBySession_Assessment_Instructor_EmailAndSession_Assessment_LevelIsNotNull(email)
        );
    }
}
