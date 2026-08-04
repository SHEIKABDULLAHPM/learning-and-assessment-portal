package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminController {

    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final AssessmentRepository assessmentRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final ProctoringSessionRepository proctoringSessionRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final AssessmentSlotRepository assessmentSlotRepository;
    private final AssessmentSubmissionRepository assessmentSubmissionRepository;
    private final AssessmentResultRepository assessmentResultRepository;
    private final ProctoringViolationRepository proctoringViolationRepository;
    private final CodingProfileRepository codingProfileRepository;
    private final SystemSettingRepository systemSettingRepository;
    private final PasswordEncoder passwordEncoder;

    // ─── Dashboard ──────────────────────────────────────────────

    @GetMapping("/dashboard/stats")
    public Map<String, Long> getDashboardStats() {
        return Map.of(
            "totalUsers", userRepository.count(),
            "totalCourses", courseRepository.count(),
            "totalAssessments", assessmentRepository.count(),
            "totalEnrollments", courseEnrollmentRepository.count()
        );
    }

    // ─── User Management ─────────────────────────────────────────

    @GetMapping("/users")
    public Page<User> getAllUsers(Pageable pageable) {
        return userRepository.findAll(pageable);
    }

    @GetMapping("/users/{userId}")
    public User getUser(@PathVariable Integer userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    @PostMapping("/users")
    public ResponseEntity<User> createUser(@RequestBody Map<String, String> body) {
        String fullName = body.get("fullName");
        String email = body.get("email");
        String password = body.get("password");
        String roleStr = body.get("role");

        if (fullName == null || fullName.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "fullName is required");
        if (email == null || email.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "email is required");
        if (password == null || password.length() < 8 || !password.matches(".*[A-Z].*") || !password.matches(".*\\d.*"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Password must be at least 8 characters with at least one uppercase letter and one digit");
        if (roleStr == null || roleStr.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "role is required");

        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already in use");
        }

        User.Role role;
        try {
            role = User.Role.valueOf(roleStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid role: " + roleStr);
        }

        User user = new User();
        user.setFullName(fullName);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(role);
        user.setAccountStatus(User.AccountStatus.ACTIVE);
        user.setAuthId("TEMP_" + System.currentTimeMillis() + "_" + java.util.UUID.randomUUID());

        User saved = userRepository.save(user);
        saved.setAuthId(role.name() + saved.getUserId());
        saved = userRepository.save(saved);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/users/{userId}")
    public User updateUser(@PathVariable Integer userId, @RequestBody Map<String, String> body) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (body.containsKey("fullName"))
            user.setFullName(body.get("fullName"));
        if (body.containsKey("email"))
            user.setEmail(body.get("email"));
        if (body.containsKey("role"))
            user.setRole(User.Role.valueOf(body.get("role").toUpperCase()));
        if (body.containsKey("accountStatus"))
            user.setAccountStatus(User.AccountStatus.valueOf(body.get("accountStatus").toUpperCase()));
        return userRepository.save(user);
    }

    @DeleteMapping("/users/{userId}")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<?> deleteUser(@PathVariable Integer userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        }
        refreshTokenRepository.deleteByUser_UserId(userId);
        quizAttemptRepository.deleteByStudent_UserId(userId);
        courseEnrollmentRepository.deleteByStudent_UserId(userId);
        assessmentSubmissionRepository.deleteByStudent_UserId(userId);
        assessmentResultRepository.deleteByStudent_UserId(userId);
        Set<Long> affectedAssessmentIds = assessmentSlotRepository
                .findByStudent_UserIdOrderByBookedAtDesc(userId)
                .stream()
                .map(slot -> slot.getAssessment().getAssessmentId())
                .collect(Collectors.toSet());
        assessmentSlotRepository.deleteByStudent_UserId(userId);
        for (Long assessmentId : affectedAssessmentIds) {
            assessmentRepository.findById(assessmentId).ifPresent(assessment -> {
                assessment.setBookedSlots(
                        (int) assessmentSlotRepository.countByAssessment_AssessmentIdAndStatusIn(assessmentId,
                                List.of(AssessmentSlot.SlotStatus.BOOKED,
                                        AssessmentSlot.SlotStatus.CONFIRMED,
                                        AssessmentSlot.SlotStatus.IN_PROGRESS)));
                assessmentRepository.save(assessment);
            });
        }
        proctoringViolationRepository.deleteBySession_Student_UserId(userId);
        proctoringSessionRepository.deleteByStudent_UserId(userId);
        codingProfileRepository.deleteByUser_UserId(userId);
        courseRepository.updateInstructorNullByInstructorUserId(userId);
        assessmentRepository.updateInstructorNullByInstructorUserId(userId);
        userRepository.deleteById(userId);
        return ResponseEntity.ok(Map.of("message", "User deleted successfully"));
    }

    @GetMapping("/instructors")
    public List<User> getInstructors() {
        return userRepository.findAll().stream()
                .filter(u -> u.getRole() == User.Role.INSTRUCTOR || u.getRole() == User.Role.ADMIN)
                .toList();
    }

    // ─── Course Assignment ───────────────────────────────────────

    @PutMapping("/courses/{courseId}/assign")
    public ResponseEntity<Course> assignCourseToInstructor(
            @PathVariable Integer courseId,
            @RequestBody Map<String, Integer> body) {
        Integer instructorId = body.get("instructorId");
        if (instructorId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "instructorId is required");
        }
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        User instructor = userRepository.findById(instructorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instructor not found"));
        if (instructor.getRole() != User.Role.INSTRUCTOR && instructor.getRole() != User.Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User must be an INSTRUCTOR or ADMIN");
        }
        course.setInstructor(instructor);
        return ResponseEntity.ok(courseRepository.save(course));
    }

    @GetMapping("/courses/unassigned")
    public List<Course> getUnassignedCourses() {
        return courseRepository.findAll().stream()
                .filter(c -> c.getInstructor() == null)
                .toList();
    }

    // ─── Assessment Assignment ───────────────────────────────────

    @PutMapping("/assessments/{assessmentId}/assign")
    public ResponseEntity<Assessment> assignAssessmentToInstructor(
            @PathVariable Long assessmentId,
            @RequestBody Map<String, Integer> body) {
        Integer instructorId = body.get("instructorId");
        if (instructorId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "instructorId is required");
        }
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        User instructor = userRepository.findById(instructorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instructor not found"));
        if (instructor.getRole() != User.Role.INSTRUCTOR && instructor.getRole() != User.Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User must be an INSTRUCTOR or ADMIN");
        }
        assessment.setInstructor(instructor);
        return ResponseEntity.ok(assessmentRepository.save(assessment));
    }

    @GetMapping("/assessments/unassigned")
    public List<Assessment> getUnassignedAssessments() {
        return assessmentRepository.findAll().stream()
                .filter(a -> a.getInstructor() == null)
                .toList();
    }

    // ─── Course Enrollment (Admin-managed) ───────────────────────

    @GetMapping("/courses/{courseId}/enrollments")
    public List<CourseEnrollment> getCourseEnrollments(@PathVariable Integer courseId) {
        return courseEnrollmentRepository.findByCourse_CourseId(courseId);
    }

    @PostMapping("/courses/{courseId}/enroll/{studentId}")
    public ResponseEntity<CourseEnrollment> enrollStudent(
            @PathVariable Integer courseId,
            @PathVariable Integer studentId) {
        if (courseEnrollmentRepository.existsByCourse_CourseIdAndStudent_UserId(courseId, studentId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Student already enrolled in this course");
        }
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        User student = userRepository.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        if (student.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User must be a STUDENT");
        }
        CourseEnrollment enrollment = CourseEnrollment.builder()
                .course(course)
                .student(student)
                .build();
        return ResponseEntity.status(HttpStatus.CREATED).body(courseEnrollmentRepository.save(enrollment));
    }

    @DeleteMapping("/courses/{courseId}/enroll/{studentId}")
    public ResponseEntity<?> unenrollStudent(
            @PathVariable Integer courseId,
            @PathVariable Integer studentId) {
        CourseEnrollment enrollment = courseEnrollmentRepository
                .findByCourse_CourseIdAndStudent_UserId(courseId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Enrollment not found"));
        courseEnrollmentRepository.delete(enrollment);
        return ResponseEntity.ok(Map.of("message", "Student unenrolled successfully"));
    }

    // ─── System Settings ────────────────────────────────────────

    @GetMapping("/settings")
    public ResponseEntity<?> getSettings() {
        SystemSetting s = systemSettingRepository.findById(1)
                .orElseGet(() -> systemSettingRepository.save(new SystemSetting()));
        return ResponseEntity.ok(Map.of(
                "enableSelfRegistration", s.getEnableSelfRegistration(),
                "enableGoogleAuth", s.getEnableGoogleAuth()
        ));
    }

    @PutMapping("/settings")
    public ResponseEntity<?> updateSettings(@RequestBody Map<String, Object> body) {
        SystemSetting s = systemSettingRepository.findById(1)
                .orElseGet(() -> systemSettingRepository.save(new SystemSetting()));
        if (body.containsKey("enableSelfRegistration")) {
            s.setEnableSelfRegistration((Boolean) body.get("enableSelfRegistration"));
        }
        if (body.containsKey("enableGoogleAuth")) {
            s.setEnableGoogleAuth((Boolean) body.get("enableGoogleAuth"));
        }
        systemSettingRepository.save(s);
        return ResponseEntity.ok(Map.of(
                "message", "Settings saved",
                "enableSelfRegistration", s.getEnableSelfRegistration(),
                "enableGoogleAuth", s.getEnableGoogleAuth()
        ));
    }
}
