package com.miniprojects.learnandassessportal.security;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.model.Quiz;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.Lesson;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.LessonRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthorizationPolicyService {

    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final ModuleRepository moduleRepository;
    private final LessonRepository lessonRepository;
    private final QuizRepository quizRepository;
    private final AssessmentRepository assessmentRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;

    public AuthorizationPolicyService(
            UserRepository userRepository,
            CourseRepository courseRepository,
            ModuleRepository moduleRepository,
            LessonRepository lessonRepository,
            QuizRepository quizRepository,
            AssessmentRepository assessmentRepository,
            CourseEnrollmentRepository courseEnrollmentRepository) {
        this.userRepository = userRepository;
        this.courseRepository = courseRepository;
        this.moduleRepository = moduleRepository;
        this.lessonRepository = lessonRepository;
        this.quizRepository = quizRepository;
        this.assessmentRepository = assessmentRepository;
        this.courseEnrollmentRepository = courseEnrollmentRepository;
    }

    public User requireUser(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    public void assertInstructorOrAdmin(User user) {
        if (user.getRole() != User.Role.INSTRUCTOR && user.getRole() != User.Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Instructor or admin role required");
        }
    }

    public void assertCourseAccess(Integer courseId, String email) {
        User user = requireUser(email);
        if (user.getRole() == User.Role.ADMIN) {
            return;
        }
        // Instructors with content-management on this course may always read it.
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        if (course.getInstructor() != null && email.equalsIgnoreCase(course.getInstructor().getEmail())) {
            return;
        }
        // Otherwise the caller must be an enrolled student.
        if (user.getRole() == User.Role.STUDENT
                && courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(courseId, user.getUserId())) {
            return;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "You are not enrolled in this course");
    }

    /** Grants content access by moduleId: owner/instructor/admin or enrolled student. */
    public void assertModuleAccess(Integer moduleId, String email) {
        Module module = moduleRepository.findById(moduleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Module not found"));
        if (module.getCourse() != null) {
            assertCourseAccess(module.getCourse().getCourseId(), email);
        }
    }

    public void assertCourseOwner(Integer courseId, String email) {
        User user = requireUser(email);
        if (user.getRole() == User.Role.ADMIN) {
            return;
        }
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        if (course.getInstructor() == null || !email.equalsIgnoreCase(course.getInstructor().getEmail())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this course");
        }
    }

    public void assertModuleOwner(Integer moduleId, String email) {
        User user = requireUser(email);
        if (user.getRole() == User.Role.ADMIN) {
            return;
        }
        Module module = moduleRepository.findById(moduleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Module not found"));
        if (module.getCourse() == null || module.getCourse().getInstructor() == null
                || !email.equalsIgnoreCase(module.getCourse().getInstructor().getEmail())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this module");
        }
    }

    public void assertLessonOwner(Long lessonId, String email) {
        User user = requireUser(email);
        if (user.getRole() == User.Role.ADMIN) {
            return;
        }
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lesson not found"));
        if (lesson.getModule() == null || lesson.getModule().getCourse() == null
                || lesson.getModule().getCourse().getInstructor() == null
                || !email.equalsIgnoreCase(lesson.getModule().getCourse().getInstructor().getEmail())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this lesson");
        }
    }

    public void assertQuizOwner(Long quizId, String email) {
        User user = requireUser(email);
        if (user.getRole() == User.Role.ADMIN) {
            return;
        }
        Quiz quiz = quizRepository.findById(quizId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Quiz not found"));
        if (quiz.getModule() == null || quiz.getModule().getCourse() == null
                || quiz.getModule().getCourse().getInstructor() == null
                || !email.equalsIgnoreCase(quiz.getModule().getCourse().getInstructor().getEmail())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this quiz");
        }
    }

    public void assertAssessmentOwner(Long assessmentId, String email) {
        User user = requireUser(email);
        if (user.getRole() == User.Role.ADMIN) {
            return;
        }
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        if (assessment.getInstructor() == null || !email.equalsIgnoreCase(assessment.getInstructor().getEmail())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this assessment");
        }
    }
}
