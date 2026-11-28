package com.miniprojects.learnandassessportal.security;

import com.miniprojects.learnandassessportal.model.Course;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.model.Quiz;
import com.miniprojects.learnandassessportal.model.Assessment;
import com.miniprojects.learnandassessportal.model.CodeReviewQuery;
import com.miniprojects.learnandassessportal.model.Lesson;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.AssessmentRepository;
import com.miniprojects.learnandassessportal.repository.CourseLevelRepository;
import com.miniprojects.learnandassessportal.repository.CourseRepository;
import com.miniprojects.learnandassessportal.repository.CourseEnrollmentRepository;
import com.miniprojects.learnandassessportal.repository.LessonRepository;
import com.miniprojects.learnandassessportal.repository.ModuleRepository;
import com.miniprojects.learnandassessportal.repository.QuizAttemptRepository;
import com.miniprojects.learnandassessportal.repository.QuizRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.LevelProgressionService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class AuthorizationPolicyService {

    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseLevelRepository courseLevelRepository;
    private final ModuleRepository moduleRepository;
    private final LessonRepository lessonRepository;
    private final QuizRepository quizRepository;
    private final AssessmentRepository assessmentRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final LevelProgressionService levelProgressionService;

    public AuthorizationPolicyService(
            UserRepository userRepository,
            CourseRepository courseRepository,
            CourseLevelRepository courseLevelRepository,
            ModuleRepository moduleRepository,
            LessonRepository lessonRepository,
            QuizRepository quizRepository,
            AssessmentRepository assessmentRepository,
            CourseEnrollmentRepository courseEnrollmentRepository,
            QuizAttemptRepository quizAttemptRepository,
            LevelProgressionService levelProgressionService) {
        this.userRepository = userRepository;
        this.courseRepository = courseRepository;
        this.courseLevelRepository = courseLevelRepository;
        this.moduleRepository = moduleRepository;
        this.lessonRepository = lessonRepository;
        this.quizRepository = quizRepository;
        this.assessmentRepository = assessmentRepository;
        this.courseEnrollmentRepository = courseEnrollmentRepository;
        this.quizAttemptRepository = quizAttemptRepository;
        this.levelProgressionService = levelProgressionService;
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
        // Level-linked modules use the level workflow, including publication and
        // progression gates. This also protects direct module-ID access; list
        // filtering alone is not sufficient authorization.
        if (module.getLevel() != null) {
            User user = requireUser(email);
            if (user.getRole() == User.Role.STUDENT) {
                if (module.getLevel().getStatus() != CourseLevel.LevelStatus.PUBLISHED) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                            "This level is not published");
                }
                levelProgressionService.assertLevelContentAccessible(
                        user.getUserId(), module.getLevel().getLevelId());
            }
            return;
        }
        // Enforce sequential unlock for students: module N is only reachable after
        // module N-1's quiz has been passed (client-side gating is not sufficient).
        assertModuleUnlocked(moduleId, email);
    }

    /**
     * Server-side sequential module unlock. Students can only access a module whose
     * immediate predecessor's quiz has been passed (best attempt >= 50%). The first
     * module and instructor/admin accounts are always allowed.
     */
    public void assertModuleUnlocked(Integer moduleId, String email) {
        User user = requireUser(email);
        if (user.getRole() != User.Role.STUDENT) {
            return;
        }
        Module module = moduleRepository.findById(moduleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Module not found"));
        if (module.getCourse() == null) {
            return;
        }
        int index = moduleIndexInCourse(module.getCourse().getCourseId(), moduleId);
        if (index <= 0) {
            return;
        }
        List<Module> ordered = moduleRepository
                .findByCourse_CourseIdOrderByModuleOrderAsc(module.getCourse().getCourseId());
        Module previous = ordered.get(index - 1);
        boolean previousPassed = quizAttemptRepository
                .existsByStudent_UserIdAndQuiz_Module_ModuleIdAndPercentageGreaterThanEqual(
                        user.getUserId(), previous.getModuleId(), 50.0);
        if (!previousPassed) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Pass the previous module's quiz to unlock this module");
        }
    }

    /** Ordered index of a module within its course, or -1 if not found. */
    public int moduleIndexInCourse(Integer courseId, Integer moduleId) {
        List<Module> ordered = moduleRepository.findByCourse_CourseIdOrderByModuleOrderAsc(courseId);
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).getModuleId().equals(moduleId)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Non-throwing lock check for students (used to strip locked-module content from
     * list responses). Always false for instructors/admins and for level-linked modules.
     */
    public boolean isStudentModuleLocked(Integer moduleId, String email) {
        User user = requireUser(email);
        if (user.getRole() != User.Role.STUDENT) {
            return false;
        }
        Module module = moduleRepository.findById(moduleId).orElse(null);
        if (module == null || module.getCourse() == null) {
            return false;
        }
        // Level-linked modules are managed by LevelProgress, not module ordering
        if (module.getLevel() != null) {
            return false;
        }
        int index = moduleIndexInCourse(module.getCourse().getCourseId(), moduleId);
        if (index <= 0) {
            return false;
        }
        List<Module> ordered = moduleRepository
                .findByCourse_CourseIdOrderByModuleOrderAsc(module.getCourse().getCourseId());
        Module previous = ordered.get(index - 1);
        return !quizAttemptRepository
                .existsByStudent_UserIdAndQuiz_Module_ModuleIdAndPercentageGreaterThanEqual(
                        user.getUserId(), previous.getModuleId(), 50.0);
    }

    public void assertCourseOwner(Integer courseId, String email) {
        // Resolve the course FIRST so a missing course is a 404 for every role. Returning
        // early for ADMIN before this check made an admin get 200 (and then an empty or
        // misleading payload) for a genuinely bad id, where an instructor correctly got 404.
        // The ADMIN bypass below still waives OWNERSHIP only — never existence.
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        User user = requireUser(email);
        if (user.getRole() == User.Role.ADMIN) {
            return;
        }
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
        if (quiz.getLevel() != null) {
            assertLevelOwner(quiz.getLevel().getLevelId(), email);
            return;
        }
        if (quiz.getModule() == null || quiz.getModule().getCourse() == null
                || quiz.getModule().getCourse().getInstructor() == null
                || !email.equalsIgnoreCase(quiz.getModule().getCourse().getInstructor().getEmail())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this quiz");
        }
    }

    /** Level quizzes (and levels) are owned by the level's course instructor. */
    public void assertLevelOwner(Long levelId, String email) {
        // Resolve the level FIRST so a missing level is a 404 for every role. Returning
        // early for ADMIN before this check made an admin get 200 with an empty list where
        // an instructor correctly got 404 "Level not found" for the same bad id.
        // The ADMIN bypass below still waives OWNERSHIP only — never existence.
        CourseLevel level = courseLevelRepository.findById(levelId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level not found"));
        User user = requireUser(email);
        if (user.getRole() == User.Role.ADMIN) {
            return;
        }
        assertCourseOwner(level.getCourse().getCourseId(), email);
    }

    /**
     * Assessment ownership. Resolved in the same order as {@link #assertLevelOwner}:
     * existence (404) → ADMIN bypass → ownership (403). An admin therefore cannot get a
     * 200 for an assessment id that does not exist.
     */
    public void assertAssessmentOwner(Long assessmentId, String email) {
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        User user = requireUser(email);
        if (user.getRole() == User.Role.ADMIN) {
            return;
        }
        if (assessment.getInstructor() == null || !email.equalsIgnoreCase(assessment.getInstructor().getEmail())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this assessment");
        }
    }

    /**
     * Authorises a single code-review item. The instructor queue is already scoped by
     * {@code CodeReviewQueryRepository#findRelevantForInstructor}; every per-item
     * endpoint must reuse the same predicate, otherwise any instructor can read,
     * answer, resolve or re-attribute another instructor's review.
     *
     * <p>Predicate (identical to the queue query): the caller is the review's own
     * instructor, the instructor of its course, the instructor of its assessment, or
     * the item was routed to an ADMIN instructor. ADMIN bypasses ownership (never
     * existence). A {@code readOnly} call additionally allows the review's own
     * student; writes stay instructor/admin only.</p>
     */
    public void assertReviewParticipant(CodeReviewQuery review, String email, boolean readOnly) {
        if (review == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Code review query not found");
        }
        User user = requireUser(email);
        if (user.getRole() == User.Role.ADMIN) {
            return;
        }
        if (readOnly && review.getStudent() != null && sameEmail(review.getStudent(), email)) {
            return;
        }
        if (sameEmail(review.getInstructor(), email)) {
            return;
        }
        if (review.getCourse() != null && sameEmail(review.getCourse().getInstructor(), email)) {
            return;
        }
        if (review.getAssessment() != null && sameEmail(review.getAssessment().getInstructor(), email)) {
            return;
        }
        if (review.getInstructor() != null && review.getInstructor().getRole() == User.Role.ADMIN) {
            return;
        }
        if (review.getCourse() != null && review.getCourse().getInstructor() != null
                && review.getCourse().getInstructor().getRole() == User.Role.ADMIN) {
            return;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not assigned to this review");
    }

    private static boolean sameEmail(User candidate, String email) {
        return candidate != null && candidate.getEmail() != null && candidate.getEmail().equalsIgnoreCase(email);
    }
}
