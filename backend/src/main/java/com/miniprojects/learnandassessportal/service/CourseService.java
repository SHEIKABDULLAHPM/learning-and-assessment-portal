<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSlotRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class CourseService {
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ModuleRepository moduleRepository;
    @Autowired
    private QuizRepository quizRepository;
    @Autowired
    private QuizAttemptRepository quizAttemptRepository;
    @Autowired
    private AssessmentRepository assessmentRepository;
    @Autowired
    private AssessmentSlotRepository assessmentSlotRepository;
    @Autowired
    private AssessmentSubmissionRepository assessmentSubmissionRepository;
    @Autowired
    private AssessmentResultRepository assessmentResultRepository;
    @Autowired
    private ProctoringSessionRepository proctoringSessionRepository;
    @Autowired
    private ProctoringViolationRepository proctoringViolationRepository;

    public Course createCourse(Course course, String instructorEmail) {
        User instructor = userRepository.findByEmail(instructorEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instructor not found"));

        if (instructor.getRole() != User.Role.INSTRUCTOR) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only instructors can create courses");
        }

        course.setInstructor(instructor);
        return courseRepository.save(course);
    }

    public List<Course> getAllCourses() {
        return courseRepository.findAll();
    }

    public List<Course> getCoursesByInstructor(String instructorEmail) {
        return courseRepository.findByInstructor_Email(instructorEmail);
    }

    public Course updateCourse(Integer courseId, Course updatedData, String email) {
        Course existingCourse = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));

        if (!existingCourse.getInstructor().getEmail().equals(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Unauthorized: You do not own this course");
        }

        existingCourse.setTitle(updatedData.getTitle());
        existingCourse.setDescription(updatedData.getDescription());
        existingCourse.setCategory(updatedData.getCategory());

        return courseRepository.save(existingCourse);
    }

    @Transactional
    public void deleteCourse(Integer courseId, String email) {
        Course existingCourse = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));

        if (!existingCourse.getInstructor().getEmail().equals(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Unauthorized: You do not own this course");
        }

        // Remove dependent entities in FK-safe order before deleting the course.
        proctoringViolationRepository.deleteBySession_Assessment_Course_CourseId(courseId);
        proctoringSessionRepository.deleteByAssessment_Course_CourseId(courseId);
        assessmentSubmissionRepository.deleteByAssessment_Course_CourseId(courseId);
        assessmentResultRepository.deleteByAssessment_Course_CourseId(courseId);
        assessmentSlotRepository.deleteByAssessment_Course_CourseId(courseId);
        assessmentRepository.deleteByCourse_CourseId(courseId);

        quizAttemptRepository.deleteByQuiz_Module_Course_CourseId(courseId);
        quizRepository.deleteByModule_Course_CourseId(courseId);
        moduleRepository.deleteByCourse_CourseId(courseId);

        courseRepository.delete(existingCourse);
    }

    public Course getCourseById(Integer courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
    }
}
=======
package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSlotRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class CourseService {
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ModuleRepository moduleRepository;
    @Autowired
    private QuizRepository quizRepository;
    @Autowired
    private QuizAttemptRepository quizAttemptRepository;
    @Autowired
    private AssessmentRepository assessmentRepository;
    @Autowired
    private AssessmentSlotRepository assessmentSlotRepository;
    @Autowired
    private AssessmentSubmissionRepository assessmentSubmissionRepository;
    @Autowired
    private AssessmentResultRepository assessmentResultRepository;
    @Autowired
    private ProctoringSessionRepository proctoringSessionRepository;
    @Autowired
    private ProctoringViolationRepository proctoringViolationRepository;

    public Course createCourse(Course course, String instructorEmail) {
        User instructor = userRepository.findByEmail(instructorEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instructor not found"));

        if (instructor.getRole() != User.Role.INSTRUCTOR) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only instructors can create courses");
        }

        course.setInstructor(instructor);
        return courseRepository.save(course);
    }

    public List<Course> getAllCourses() {
        return courseRepository.findAll();
    }

    public List<Course> getCoursesByInstructor(String instructorEmail) {
        return courseRepository.findByInstructor_Email(instructorEmail);
    }

    public Course updateCourse(Integer courseId, Course updatedData, String email) {
        Course existingCourse = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));

        if (!existingCourse.getInstructor().getEmail().equals(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Unauthorized: You do not own this course");
        }

        existingCourse.setTitle(updatedData.getTitle());
        existingCourse.setDescription(updatedData.getDescription());
        existingCourse.setCategory(updatedData.getCategory());

        return courseRepository.save(existingCourse);
    }

    @Transactional
    public void deleteCourse(Integer courseId, String email) {
        Course existingCourse = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));

        if (!existingCourse.getInstructor().getEmail().equals(email)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Unauthorized: You do not own this course");
        }

        // Remove dependent entities in FK-safe order before deleting the course.
        proctoringViolationRepository.deleteBySession_Assessment_Course_CourseId(courseId);
        proctoringSessionRepository.deleteByAssessment_Course_CourseId(courseId);
        assessmentSubmissionRepository.deleteByAssessment_Course_CourseId(courseId);
        assessmentResultRepository.deleteByAssessment_Course_CourseId(courseId);
        assessmentSlotRepository.deleteByAssessment_Course_CourseId(courseId);
        assessmentRepository.deleteByCourse_CourseId(courseId);

        quizAttemptRepository.deleteByQuiz_Module_Course_CourseId(courseId);
        quizRepository.deleteByModule_Course_CourseId(courseId);
        moduleRepository.deleteByCourse_CourseId(courseId);

        courseRepository.delete(existingCourse);
    }

    public Course getCourseById(Integer courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
    }
}
>>>>>>> Stashed changes
