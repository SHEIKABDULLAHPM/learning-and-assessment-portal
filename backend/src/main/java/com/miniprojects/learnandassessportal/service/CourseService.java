package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AllocationEligibilityRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentResultRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSectionProgressRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.BookingSlotEligibilityRepository;
import com.miniprojects.learnandassessportal.repository.StudentBookingRepository;
import com.miniprojects.learnandassessportal.repository.AssessmentSubmissionRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.ExecutionJobRepository;
import com.miniprojects.learnandassessportal.repository.LessonProgressRepository;
import com.miniprojects.learnandassessportal.repository.LessonRepository;
import com.miniprojects.learnandassessportal.repository.LevelProgressRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringSessionRepository;
import com.miniprojects.learnandassessportal.repository.ProctoringViolationRepository;
import com.miniprojects.learnandassessportal.repository.QuestionRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.StudentLevelStatusHistoryRepository;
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
    private final AssessmentAttemptRepository assessmentAttemptRepository;
    private final AssessmentSectionProgressRepository sectionProgressRepository;
    private final com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository attendanceRepository;
    private final com.miniprojects.learnandassessportal.repository.LegacyTableCleanupRepository legacyTableCleanupRepository;
    private final ProctoringSessionRepository proctoringSessionRepository;
    private final ProctoringViolationRepository proctoringViolationRepository;
    private final CourseLevelRepository courseLevelRepository;
    private final LevelProgressRepository levelProgressRepository;
    private final StudentLevelStatusHistoryRepository studentLevelStatusHistoryRepository;
    private final BookingSlotEligibilityRepository bookingSlotEligibilityRepository;
    private final AllocationEligibilityRepository allocationEligibilityRepository;
    private final AuthorizationPolicyService authorizationPolicyService;

    @PreAuthorize("hasAnyAuthority('COURSE_CREATE', 'COURSE_EDIT')")
    @Transactional
    public Course createCourse(Course course, String instructorEmail) {
        if (course == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course data is required");
        }
        validateCourseFields(course);
        course.setTitle(course.getTitle().trim());
        User caller = authorizationPolicyService.requireUser(instructorEmail);
        authorizationPolicyService.assertInstructorOrAdmin(caller);
        User refreshedCaller = userRepository.findByEmail(instructorEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instructor not found"));
        if (caller.getRole() == User.Role.ADMIN && course.getInstructor() != null && course.getInstructor().getEmail() != null) {
            User assigned = userRepository.findByEmail(course.getInstructor().getEmail())
                    .orElse(refreshedCaller);
            course.setInstructor(assigned);
        } else {
            course.setInstructor(refreshedCaller);
        }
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
    @Transactional
    public Course updateCourse(Integer courseId, Course updatedData, String email) {
        authorizationPolicyService.assertCourseOwner(courseId, email);
        Course existingCourse = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, COURSE_NOT_FOUND));

        validateCourseFields(updatedData);
        existingCourse.setTitle(updatedData.getTitle().trim());
        existingCourse.setDescription(updatedData.getDescription());
        existingCourse.setCategory(updatedData.getCategory());
        // Thumbnail is managed by the dedicated upload/remove image endpoints.
        // A null here means the caller did not touch it (keep the current one);
        // only an explicit empty string or a value clears/sets it. Otherwise the
        // plain course-edit form (which omits thumbnail) would silently wipe it.
        if (updatedData.getThumbnail() != null) {
            existingCourse.setThumbnail(updatedData.getThumbnail());
        }

        return courseRepository.save(existingCourse);
    }

    private void validateCourseFields(Course course) {
        if (course.getTitle() == null || course.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course title is required");
        }
        if (course.getTitle().length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course title must be 255 characters or fewer");
        }
        if (course.getCategory() != null && course.getCategory().length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course category must be 255 characters or fewer");
        }
        if (course.getThumbnail() != null && course.getThumbnail().length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course thumbnail reference must be 255 characters or fewer");
        }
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
        // Legacy tables first: code_reviews holds NO ACTION keys onto the course, its
        // assessments and their results, so one review request used to block the whole
        // course cascade with FK 1451.
        legacyTableCleanupRepository.deleteForCourse(courseId);
        timeExtensionRepository.deleteByAttempt_Assessment_Course_CourseId(courseId);
        // Section clocks reference both the attempt and the section (NO ACTION), so they
        // must be removed before either parent subtree is bulk-deleted.
        sectionProgressRepository.deleteByAttempt_Assessment_Course_CourseId(courseId);
        executionJobRepository.deleteByAssessment_Course_CourseId(courseId);
        proctoringViolationRepository.deleteBySession_Assessment_Course_CourseId(courseId);
        proctoringSessionRepository.deleteByAssessment_Course_CourseId(courseId);
        assessmentSubmissionRepository.deleteByAssessment_Course_CourseId(courseId);
        // assessment_results.attempt_id and assessment_attempts.result_id point at each
        // other (both NO ACTION), so neither side can be deleted while the other
        // still references it. Clear BOTH pointers first, then delete. (V083 makes
        // the database do this as ON DELETE SET NULL; the code keeps the cascade
        // working on a database where that migration has not been applied yet.)
        assessmentResultRepository.clearAttemptPointerByCourseId(courseId);
        assessmentAttemptRepository.clearResultBackPointerByCourseId(courseId);
        // Retake chains are a self-referencing NO ACTION key; detach before deleting.
        assessmentAttemptRepository.clearParentPointerByCourseId(courseId);
        assessmentResultRepository.deleteByAssessment_Course_CourseId(courseId);
        // Attempts reference the assessments (NO ACTION FK) and are pointed back to by
        // results/submissions/time_extensions/execution_jobs (all cleared above), so the
        // attempt rows must go before the assessments themselves are removed.
        assessmentAttemptRepository.deleteByAssessment_Course_CourseId(courseId);
        // Student bookings and venue/booking-slot eligibilities are removed per
        // assessment (they reference assessment, course AND level, all NO ACTION).
        assessmentRepository.findByCourse_CourseIdOrderByScheduledAtDesc(courseId).forEach(a -> {
            // Roll-call rows reference the assessment and its slot with NO ACTION keys.
            attendanceRepository.deleteByAssessment_AssessmentId(a.getAssessmentId());
            studentBookingRepository.deleteByAssessment_AssessmentId(a.getAssessmentId());
            bookingSlotEligibilityRepository.deleteByAssessment_AssessmentId(a.getAssessmentId());
            allocationEligibilityRepository.deleteByAssessment_AssessmentId(a.getAssessmentId());
        });
        assessmentRepository.deleteByCourse_CourseId(courseId);

        quizAttemptRepository.deleteByQuiz_Module_Course_CourseId(courseId);
        questionRepository.deleteByQuiz_Module_Course_CourseId(courseId);
        quizRepository.deleteByModule_Course_CourseId(courseId);

        lessonProgressRepository.deleteByLesson_Module_Course_CourseId(courseId);
        lessonRepository.deleteByModule_Course_CourseId(courseId);
        moduleRepository.deleteByCourse_CourseId(courseId);

        courseEnrollmentRepository.deleteByCourse_CourseId(courseId);

        // Course-scoped booking/venue eligibilities, then the level subtree
        // (course_levels and every NO ACTION child that references it or the
        // course directly) — deleting the course row would otherwise raise an
        // FK constraint error.
        bookingSlotEligibilityRepository.deleteByCourse_CourseId(courseId);
        allocationEligibilityRepository.deleteByCourse_CourseId(courseId);
        levelProgressRepository.deleteByCourse_CourseId(courseId);
        studentLevelStatusHistoryRepository.deleteByCourse_CourseId(courseId);
        courseLevelRepository.deleteByCourse_CourseId(courseId);

        courseRepository.delete(existingCourse);
    }

    @Transactional(readOnly = true)
    public Course getCourseById(Integer courseId) {
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, COURSE_NOT_FOUND));
    }
}
