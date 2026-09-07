package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseEnrollment;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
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

    @GetMapping("/dashboard/stats")
    public Map<String, Object> getInstructorDashboardStats(
            @AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails) {
        String email = userDetails.getUsername();
        List<Course> myCourses = courseRepository.findByInstructor_Email(email);
        long totalEnrollments = myCourses.stream()
                .mapToLong(c -> courseEnrollmentRepository.countByCourse_CourseId(c.getCourseId()))
                .sum();
        long totalStudents = myCourses.stream()
                .flatMap(c -> courseEnrollmentRepository.findByCourse_CourseId(c.getCourseId()).stream())
                .map(CourseEnrollment::getStudent)
                .distinct()
                .count();
        List<Assessment> myAssessments = assessmentRepository.findByInstructor_EmailOrderByScheduledAtDesc(email);
        // Only count level-linked assessments — standalone assessments are
        // auto-generated when a course is created, not manually created by the instructor.
        List<Assessment> instructorAssessments = myAssessments.stream()
                .filter(a -> a.getLevel() != null)
                .toList();
        long totalResults = instructorAssessments.isEmpty()
                ? 0
                : instructorAssessments.stream()
                        .flatMap(a -> assessmentResultRepository
                                .findByAssessment_AssessmentIdOrderByPercentageDesc(a.getAssessmentId())
                                .stream())
                        .count();
        long totalViolations = instructorAssessments.isEmpty()
                ? 0
                : instructorAssessments.stream()
                        .flatMap(a -> proctoringViolationRepository
                                .findBySession_Assessment_AssessmentIdOrderByDetectedAtDesc(a.getAssessmentId())
                                .stream())
                        .count();
        return Map.of(
            "totalCourses", myCourses.size(),
            "totalStudents", totalStudents,
            "totalEnrollments", totalEnrollments,
            "totalAssessments", (long) instructorAssessments.size(),
            "totalResults", totalResults,
            "totalViolations", totalViolations
        );
    }
}
