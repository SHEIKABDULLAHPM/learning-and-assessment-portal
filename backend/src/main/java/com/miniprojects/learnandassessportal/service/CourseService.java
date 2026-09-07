package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.ExecutionJobRepository;
import com.miniprojects.learnandassessportal.repository.LessonProgressRepository;
import com.miniprojects.learnandassessportal.repository.LessonRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.QuestionRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.TimeExtensionRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CourseService {
    private static final String COURSE_NOT_FOUND = "Course not found";

    private final CourseRepository courseRepository;
    private final UserRepository userRepository;
    private final ModuleRepository moduleRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final QuestionRepository questionRepository;
    private final LessonRepository lessonRepository;
    private final LessonProgressRepository lessonProgressRepository;
    private final TimeExtensionRepository timeExtensionRepository;
    private final ExecutionJobRepository executionJobRepository;
    private final AssessmentRepository assessmentRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final AssessmentSubmissionRepository assessmentSubmissionRepository;
    private final AssessmentResultRepository assessmentResultRepository;
    private final ProctoringSessionRepository proctoringSessionRepository;
    private final ProctoringViolationRepository proctoringViolationRepository;
    private final AuthorizationPolicyService authorizationPolicyService;

    @PreAuthorize("hasAuthority('COURSE_CREATE')")
    public Course createCourse(Course course, String instructorEmail) {
        if (course == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course data is required");
        }
        if (course.getTitle() == null || course.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course title is required");
        }
        User instructor = authorizationPolicyService.requireUser(instructorEmail);
        authorizationPolicyService.assertInstructorOrAdmin(instructor);
        User refreshedInstructor = userRepository.findByEmail(instructorEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instructor not found"));
        course.setInstructor(refreshedInstructor);
        return courseRepository.save(course);
    }

    @Transactional(readOnly = true)
    public List<Course> getAllCourses() {
        return courseRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Course> getCoursesByInstructor(String instructorEmail) {
        return courseRepository.findByInstructor_Email(instructorEmail);
    }

    @PreAuthorize("hasAuthority('COURSE_EDIT')")
    public Course updateCourse(Integer courseId, Course updatedData, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        Course existingCourse = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, COURSE_NOT_FOUND));

        existingCourse.setTitle(updatedData.getTitle());
        existingCourse.setDescription(updatedData.getDescription());
        existingCourse.setCategory(updatedData.getCategory());
        existingCourse.setThumbnail(updatedData.getThumbnail());

        return courseRepository.save(existingCourse);
    }

    @Transactional
    @PreAuthorize("hasAuthority('COURSE_DELETE')")
    public void deleteCourse(Integer courseId, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        Course existingCourse = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, COURSE_NOT_FOUND));

        // Remove dependent entities in FK-safe order before deleting the course.
        // Every table whose FK points back into this course's subtree with a
        // NO ACTION rule MUST be emptied before its parent bulk-delete runs,
        // otherwise the derived bulk deletes below (which bypass JPA cascade)
        // would raise an FK constraint error — and no other course's data may
        // be touched, so all scoping is courseId-based.
        timeExtensionRepository.deleteByAttempt_Assessment_Course_CourseId(courseId);
        executionJobRepository.deleteByAssessment_Course_CourseId(courseId);
        proctoringViolationRepository.deleteBySession_Assessment_Course_CourseId(courseId);
        proctoringSessionRepository.deleteByAssessment_Course_CourseId(courseId);
        assessmentSubmissionRepository.deleteByAssessment_Course_CourseId(courseId);
        assessmentResultRepository.deleteByAssessment_Course_CourseId(courseId);
        // Student bookings will be cascade-deleted when assessments are removed
        assessmentRepository.findByCourse_CourseIdOrderByScheduledAtDesc(courseId).forEach(a ->
            studentBookingRepository.deleteByAssessment_AssessmentId(a.getAssessmentId()));
        assessmentRepository.deleteByCourse_CourseId(courseId);

        quizAttemptRepository.deleteByQuiz_Module_Course_CourseId(courseId);
        questionRepository.deleteByQuiz_Module_Course_CourseId(courseId);
        quizRepository.deleteByModule_Course_CourseId(courseId);

        lessonProgressRepository.deleteByLesson_Module_Course_CourseId(courseId);
        lessonRepository.deleteByModule_Course_CourseId(courseId);
        moduleRepository.deleteByCourse_CourseId(courseId);

        courseEnrollmentRepository.deleteByCourse_CourseId(courseId);

        courseRepository.delete(existingCourse);
    }

    @Transactional(readOnly = true)
    public Course getCourseById(Integer courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, COURSE_NOT_FOUND));
    }
}
