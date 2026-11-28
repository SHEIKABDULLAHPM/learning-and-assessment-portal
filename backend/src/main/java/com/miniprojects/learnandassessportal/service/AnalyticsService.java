package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.AssessmentBlueprint;
import com.miniprojects.learnandassessportal.model.AssessmentResult;
import com.miniprojects.learnandassessportal.model.BookingSlot;
import com.miniprojects.learnandassessportal.model.Course;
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
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Unified, consistent analytics across Student, Instructor, and Admin dashboards.
 * Uses the exact same database sources and result statuses as the core assessment engine.
 */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseEnrollmentRepository enrollmentRepository;
    private final AssessmentRepository assessmentRepository;
    private final AssessmentResultRepository resultRepository;
    private final AssessmentBlueprintRepository blueprintRepository;
    private final BookingSlotRepository bookingSlotRepository;
    private final ProgramOutcomeRepository programOutcomeRepository;

    @Transactional(readOnly = true)
    public Map<String, Object> getStudentOverview(String email) {
        User student = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        List<CourseEnrollment> enrollments = enrollmentRepository.findByStudent_UserId(student.getUserId());
        long completedCourses = enrollments.stream()
                .filter(e -> Boolean.TRUE.equals(e.getCompleted()))
                .count();

        List<AssessmentResult> results = resultRepository.findByStudent_UserIdOrderByCompletedAtDesc(student.getUserId());
        long cleared = 0;
        long notCleared = 0;
        long pending = 0;
        double sumPct = 0.0;
        long gradedCount = 0;
        List<Map<String, Object>> recentResults = new ArrayList<>();

        for (AssessmentResult r : results) {
            if (r.getFinalStatus() == AssessmentResult.FinalStatus.CLEARED) {
                cleared++;
            } else if (r.getFinalStatus() == AssessmentResult.FinalStatus.NOT_CLEARED
                    || r.getFinalStatus() == AssessmentResult.FinalStatus.BLOCKED) {
                notCleared++;
            } else {
                pending++;
            }
            if (r.getFinalStatus() != AssessmentResult.FinalStatus.PENDING && r.getPercentage() != null) {
                sumPct += r.getPercentage();
                gradedCount++;
            }
            if (recentResults.size() < 5) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("assessmentId", r.getAssessment() != null ? r.getAssessment().getAssessmentId() : null);
                item.put("assessmentTitle", r.getAssessment() != null ? r.getAssessment().getTitle() : "Assessment");
                item.put("finalStatus", r.getFinalStatus() != null ? r.getFinalStatus().name() : "PENDING");
                item.put("percentage", r.getFinalStatus() == AssessmentResult.FinalStatus.PENDING ? null : r.getPercentage());
                item.put("completedAt", r.getCompletedAt());
                recentResults.add(item);
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("enrolledCourses", enrollments.size());
        out.put("completedCourses", completedCourses);
        out.put("totalResults", results.size());
        out.put("clearedAssessments", cleared);
        out.put("notClearedAssessments", notCleared);
        out.put("pendingAssessments", pending);
        out.put("averagePercentage", gradedCount > 0 ? Math.round((sumPct / gradedCount) * 100.0) / 100.0 : 0.0);
        out.put("recentResults", recentResults);
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getInstructorOverview(String email) {
        List<Course> courses = courseRepository.findByInstructor_Email(email);
        List<Integer> courseIds = courses.stream().map(Course::getCourseId).toList();
        long totalEnrollments = courseIds.isEmpty() ? 0L : enrollmentRepository.countByCourseIds(courseIds);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ownedCourses", courses.size());
        out.put("totalEnrollments", totalEnrollments);
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAdminOverview() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalProgramOutcomes", programOutcomeRepository.count());
        out.put("totalCourses", courseRepository.count());
        out.put("totalAssessments", assessmentRepository.count());
        out.put("clearedResults", resultRepository.countByFinalStatus(AssessmentResult.FinalStatus.CLEARED));
        out.put("notClearedResults", resultRepository.countByFinalStatus(AssessmentResult.FinalStatus.NOT_CLEARED));
        out.put("pendingResults", resultRepository.countByFinalStatus(AssessmentResult.FinalStatus.PENDING));
        out.put("openBookingSlots", bookingSlotRepository.countByStatus(BookingSlot.SlotStatus.ACTIVE));
        out.put("activeBlueprints", blueprintRepository.findAll().stream()
                .filter(b -> b.getStatus() == AssessmentBlueprint.Status.ACTIVE).count());
        return out;
    }
}
