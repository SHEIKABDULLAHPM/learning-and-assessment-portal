package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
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

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@org.springframework.transaction.annotation.Transactional
public class AdminController {

    private final com.miniprojects.learnandassessportal.repository.LegacyTableCleanupRepository legacyTableCleanupRepository;
    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final AssessmentRepository assessmentRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final ProctoringSessionRepository proctoringSessionRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final AssessmentSubmissionRepository assessmentSubmissionRepository;
    private final AssessmentResultRepository assessmentResultRepository;
    private final AssessmentAttemptRepository assessmentAttemptRepository;
    private final ProctoringViolationRepository proctoringViolationRepository;
    private final CodingProfileRepository codingProfileRepository;
    private final SystemSettingRepository systemSettingRepository;
    private final AssessmentCategoryRepository categoryRepository;
    private final AssessmentTypeRepository typeRepository;
    private final InstructorTypeAssignmentRepository instructorTypeAssignmentRepository;
    private final PracticeSubmissionRepository practiceSubmissionRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final BookingSlotRepository bookingSlotRepository;
    private final LessonProgressRepository lessonProgressRepository;
    private final PasswordEncoder passwordEncoder;
    private final CourseLevelRepository courseLevelRepository;
    private final LevelProgressRepository levelProgressRepository;
    private final StudentLevelStatusHistoryRepository studentLevelStatusHistoryRepository;
    private final com.miniprojects.learnandassessportal.service.LevelProgressionService levelProgressionService;
    private final com.miniprojects.learnandassessportal.service.AdminStudentManagementService studentManagementService;
    private final com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository assessmentAttendanceRepository;
    private final com.miniprojects.learnandassessportal.repository.ExecutionJobRepository executionJobRepository;
    private final com.miniprojects.learnandassessportal.repository.PracticeProgressRepository practiceProgressRepository;
    private final com.miniprojects.learnandassessportal.repository.CodeReviewQueryRepository codeReviewQueryRepository;
    private final com.miniprojects.learnandassessportal.repository.CodeReviewMessageRepository codeReviewMessageRepository;
    private final com.miniprojects.learnandassessportal.repository.AssessmentSectionProgressRepository assessmentSectionProgressRepository;
    private final com.miniprojects.learnandassessportal.repository.TimeExtensionRepository timeExtensionRepository;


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
        if (body.containsKey("password")) {
            String password = body.get("password");
            if (password == null || password.length() < 8 || !password.matches(".*[A-Z].*") || !password.matches(".*\\d.*"))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Password must be at least 8 characters with at least one uppercase letter and one digit");
            user.setPasswordHash(passwordEncoder.encode(password));
        }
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
        lessonProgressRepository.deleteByStudent_UserId(userId);
        practiceSubmissionRepository.deleteByUser_UserId(userId);
        courseEnrollmentRepository.deleteByStudent_UserId(userId);
        assessmentSubmissionRepository.deleteByStudent_UserId(userId);
        // Attendance holds a NO ACTION key on BOTH ends: the student who was rolled call and
        // the instructor who marked them. Without this, deleting any student who ever sat an
        // exam failed with a 400 "violates a data constraint" — the seat row is the student's
        // own record, so it goes with them, while the marker is only detached (their other
        // roll calls are not theirs to lose).
        assessmentAttendanceRepository.deleteByStudent_UserId(userId);
        assessmentAttendanceRepository.clearMarkerByUserId(userId);
        // Legacy tables (code_reviews / code_review_messages / assessment_slots) have no
        // entity any more but still hold NO ACTION keys onto the user AND onto the result
        // row a review points at, so they must go before the result delete below.
        legacyTableCleanupRepository.deleteForUser(userId);
        // Coding/judging artefacts and code review carry the same NO ACTION references.
        executionJobRepository.deleteByStudent_UserId(userId);
        practiceProgressRepository.deleteByUser_UserId(userId);
        codeReviewMessageRepository.deleteBySender_UserId(userId);
        codeReviewQueryRepository.deleteByStudent_UserId(userId);
        codeReviewQueryRepository.deleteByInstructor_UserId(userId);
        // assessment_results.attempt_id and assessment_attempts.result_id point at each
        // other (both NO ACTION), and the attempt rows also point at the user being
        // deleted (NO ACTION). Deleting the results first trips the attempt's
        // back-pointer, and the attempt rows were never deleted at all — so deleting a
        // student who has any attempt failed with an FK 1451. Clear BOTH pointers and
        // delete the attempts (the permanent per-try audit record goes with the user
        // they belong to) before the results go.
        //
        // Everything that hangs off an attempt must go FIRST: proctoring_sessions
        // .attempt_id, assessment_section_progress.attempt_id and time_extensions
        // .attempt_id are all NO ACTION, and the attempt's own parent_attempt_id is a
        // self-reference. Deleting the attempts before the sessions that point at them
        // failed with FK 1451 (proven live: a student who ever sat a proctored exam could
        // not be deleted). The rows are personal to the student, so they go with them.
        assessmentSectionProgressRepository.deleteByAttempt_Student_UserId(userId);
        timeExtensionRepository.deleteByAttempt_Student_UserId(userId);
        assessmentAttemptRepository.clearParentPointerByStudentId(userId);
        assessmentResultRepository.clearAttemptPointerByStudentId(userId);
        assessmentAttemptRepository.clearResultBackPointerByStudentId(userId);
        proctoringViolationRepository.deleteBySession_Student_UserId(userId);
        proctoringSessionRepository.deleteByStudent_UserId(userId);
        assessmentResultRepository.deleteByStudent_UserId(userId);
        assessmentAttemptRepository.deleteByStudent_UserId(userId);
        // Release the venue-seat counters held by this user's active bookings BEFORE
        // deleting them, otherwise the booking slot booked_count stays inflated and the
        // affected windows permanently lose capacity. Statuses that hold a seat:
        // BOOKED/CONFIRMED/CHECKED_IN/IN_PROGRESS (completed/cancelled/expired do not).
        List<com.miniprojects.learnandassessportal.model.StudentBooking> sealedBookings =
                studentBookingRepository.findByStudent_UserIdAndStatusIn(
                        userId, List.of(
                                com.miniprojects.learnandassessportal.model.StudentBooking.BookingStatus.BOOKED,
                                com.miniprojects.learnandassessportal.model.StudentBooking.BookingStatus.CONFIRMED,
                                com.miniprojects.learnandassessportal.model.StudentBooking.BookingStatus.CHECKED_IN,
                                com.miniprojects.learnandassessportal.model.StudentBooking.BookingStatus.IN_PROGRESS));
        Set<com.miniprojects.learnandassessportal.model.BookingSlot> slotsToRecompute = new LinkedHashSet<>();
        for (com.miniprojects.learnandassessportal.model.StudentBooking b : sealedBookings) {
            if (b.getSlot() != null && b.getSlot().getSlotId() != null) {
                slotsToRecompute.add(b.getSlot());
            }
        }
        studentBookingRepository.deleteByStudent_UserId(userId);
        // Recompute each affected slot's booked_count from the remaining ACTIVE bookings
        // (clamped >= 0), mirroring BookingEngine.expireActiveBookings.
        for (com.miniprojects.learnandassessportal.model.BookingSlot slotRef : slotsToRecompute) {
            bookingSlotRepository.findById(slotRef.getSlotId()).ifPresent(slot -> {
                long active = studentBookingRepository.countBySlot_SlotIdAndStatusIn(
                        slot.getSlotId(), List.of(
                                com.miniprojects.learnandassessportal.model.StudentBooking.BookingStatus.BOOKED,
                                com.miniprojects.learnandassessportal.model.StudentBooking.BookingStatus.CONFIRMED,
                                com.miniprojects.learnandassessportal.model.StudentBooking.BookingStatus.CHECKED_IN,
                                com.miniprojects.learnandassessportal.model.StudentBooking.BookingStatus.IN_PROGRESS));
                int recomputed = (int) Math.max(0, active);
                if (slot.getBookedCount() == null || slot.getBookedCount() != recomputed) {
                    slot.setBookedCount(recomputed);
                    slot.setUpdatedAt(java.time.LocalDateTime.now());
                    bookingSlotRepository.save(slot);
                }
            });
        }
        // A staff member may be referenced as the actor who rejected or flagged a session.
        // Detach them; the student's session and evidence stay where they belong.
        proctoringSessionRepository.clearRejecterByUserId(userId);
        proctoringSessionRepository.clearFlaggerByUserId(userId);
        codingProfileRepository.deleteByUser_UserId(userId);
        instructorTypeAssignmentRepository.deleteByUser_UserId(userId);
        // Level progression and its audit trail. Both tables hold NO ACTION foreign
        // keys to users, so they must be cleared explicitly or deleting any student
        // enrolled in a levelled course fails with a constraint violation:
        //   level_progress.student_id               -> users
        //   student_level_status_history.student_id -> users  (the subject)
        //   student_level_status_history.changed_by -> users  (the actor)
        // The changed_by pass matters for instructors/admins: a user who only ever
        // reviewed someone else's level status is not matched by the student_id
        // delete, and would remain referenced.
        studentLevelStatusHistoryRepository.deleteByChangedBy_UserId(userId);
        studentLevelStatusHistoryRepository.deleteByStudent_UserId(userId);
        levelProgressRepository.deleteByStudent_UserId(userId);
        courseRepository.updateInstructorNullByInstructorUserId(userId);
        assessmentRepository.updateInstructorNullByInstructorUserId(userId);
        userRepository.deleteById(userId);
        return ResponseEntity.ok(Map.of("message", "User deleted successfully"));
    }

    @GetMapping("/instructors")
    public List<User> getInstructors() {
        // Filtered in the database — loading every user and filtering in Java
        // puts the whole user table on the request thread.
        return userRepository.findByRoleIn(List.of(User.Role.INSTRUCTOR, User.Role.ADMIN));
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
        // Filtered in the database — see getInstructors().
        return courseRepository.findByInstructorIsNull();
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

    // ─── Level-wise Enrollment (Admin) ─────────────────────────

    /**
     * Level-wise enrollment summary for a course: for each level, the count of
     * enrolled students and how many have reached each status.
     */
    @GetMapping("/courses/{courseId}/level-summary")
    public List<Map<String, Object>> getLevelWiseSummary(@PathVariable Integer courseId) {
        List<CourseLevel> levels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId);
        List<Map<String, Object>> result = new java.util.ArrayList<>();
        for (CourseLevel level : levels) {
            List<LevelProgress> progressList = levelProgressRepository.findByLevel_LevelIdOrderByStudent_FullNameAsc(level.getLevelId());
            long completed = progressList.stream().filter(p -> p.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED).count();
            long inProgress = progressList.stream().filter(p -> p.getLevelStatus() == LevelProgress.LevelOverallStatus.IN_PROGRESS).count();
            long locked = progressList.stream().filter(p -> p.getLevelStatus() == LevelProgress.LevelOverallStatus.LOCKED).count();
            long failed = progressList.stream().filter(p -> p.getLevelStatus() == LevelProgress.LevelOverallStatus.FAILED).count();
            result.add(java.util.Map.of(
                "levelId", level.getLevelId(),
                "levelNumber", level.getLevelNumber(),
                "title", level.getTitle(),
                "status", level.getStatus().name(),
                "totalStudents", progressList.size(),
                "completed", completed,
                "inProgress", inProgress,
                "locked", locked,
                "failed", failed
            ));
        }
        return result;
    }

    /**
     * Enrolled students for a specific level with their progress details.
     */
    @GetMapping("/courses/{courseId}/levels/{levelId}/level-enrollments")
    public List<Map<String, Object>> getLevelEnrollments(
            @PathVariable Integer courseId, @PathVariable Long levelId) {
        CourseLevel level = courseLevelRepository.findById(levelId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level not found"));
        // Verify level belongs to the course
        if (level.getCourse() == null || !level.getCourse().getCourseId().equals(courseId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Level not found in this course");
        }
        List<LevelProgress> progressList = levelProgressRepository.findByLevel_LevelIdOrderByStudent_FullNameAsc(levelId);
        return progressList.stream().map(p -> {
            Map<String, Object> entry = new java.util.LinkedHashMap<>();
            entry.put("userId", p.getStudent().getUserId());
            entry.put("fullName", p.getStudent().getFullName());
            entry.put("email", p.getStudent().getEmail());
            entry.put("levelStatus", p.getLevelStatus().name());
            entry.put("learningStatus", p.getLearningStatus().name());
            entry.put("quizStatus", p.getQuizStatus().name());
            entry.put("assessmentStatus", p.getAssessmentStatus().name());
            entry.put("overallStatus", p.getOverallStatus().name());
            entry.put("completedAt", p.getCompletedAt());
            entry.put("updatedAt", p.getUpdatedAt());
            return entry;
        }).toList();
    }

    // ─── Student Management (Course-Level Progression) ───────────
    //
    // Unified Admin Student Management replacing the legacy enrollment UI.
    // Server-side pagination/filtering (page/size/search/courseId/levelId/status);
    // all progression state changes delegate to AdminStudentManagementService →
    // StudentProgressionService (controllers never write progress_status directly).

    @GetMapping("/students")
    public org.springframework.data.domain.Page<Map<String, Object>> getStudents(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Integer courseId,
            @RequestParam(required = false) Long levelId,
            @RequestParam(required = false) String status) {
        return studentManagementService.listStudents(page, size, search, courseId, levelId, status);
    }

    @GetMapping("/students/{studentId}")
    public Map<String, Object> getStudentDetail(@PathVariable Integer studentId) {
        return studentManagementService.getStudentDetail(studentId);
    }

    @GetMapping("/students/{studentId}/courses")
    public List<Map<String, Object>> getStudentCourses(@PathVariable Integer studentId) {
        return studentManagementService.getStudentCourses(studentId);
    }

    @GetMapping("/students/{studentId}/courses/{courseId}")
    public Map<String, Object> getStudentCourse(@PathVariable Integer studentId,
                                                @PathVariable Integer courseId) {
        return studentManagementService.getStudentCourse(studentId, courseId);
    }

    @GetMapping("/students/{studentId}/courses/{courseId}/levels")
    public Map<String, Object> getStudentCourseLevels(@PathVariable Integer studentId,
                                                      @PathVariable Integer courseId) {
        return studentManagementService.getStudentCourseLevels(studentId, courseId);
    }

    /**
     * Admin manual status override. Body: {@code {"status": "CLEARED", "reason": "..."}}.
     * Valid canonical statuses: CLEARED, NOT_CLEARED, BLOCKED (LOCKED is derived, never writable).
     * Response includes the resulting progression for the whole (course) level set.
     */
    @PatchMapping("/students/{studentId}/courses/{courseId}/levels/{levelId}/status")
    public Map<String, Object> setStudentLevelStatus(
            @PathVariable Integer studentId,
            @PathVariable Integer courseId,
            @PathVariable Long levelId,
            @RequestBody Map<String, String> body,
            @org.springframework.security.core.annotation.AuthenticationPrincipal
            org.springframework.security.core.userdetails.UserDetails userDetails) {
        String status = body.get("status");
        String reason = body.get("reason");
        if (status == null || status.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "status is required");
        }
        // Resolve the acting admin id for the audit trail.
        Integer adminId = userDetails == null ? null
                : userRepository.findByEmail(userDetails.getUsername()).map(u -> u.getUserId()).orElse(null);
        return studentManagementService.setLevelStatus(adminId, studentId, courseId, levelId, status, reason);
    }

    // ─── System Settings ────────────────────────────────────────

    @GetMapping("/settings")
    public ResponseEntity<?> getSettings() {
        SystemSetting s = systemSettingRepository.findById(1)
                .orElseGet(() -> systemSettingRepository.save(new SystemSetting()));
        return ResponseEntity.ok(settingsPayload(s));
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
        if (body.containsKey("bookingSlotCleanupHours")) {
            s.setBookingSlotCleanupHours(Math.max(intOrThrow(body.get("bookingSlotCleanupHours"),
                    "bookingSlotCleanupHours"), 0));
        }
        // --- Proctoring evidence retention (authoritative; see EvidenceRetentionService) ---
        if (body.containsKey("proctoringEvidenceRetentionDays")) {
            s.setProctoringEvidenceRetentionDays(intOrThrow(
                    body.get("proctoringEvidenceRetentionDays"), "proctoringEvidenceRetentionDays"));
        }
        if (body.containsKey("proctoringLogRetentionDays")) {
            s.setProctoringLogRetentionDays(intOrThrow(
                    body.get("proctoringLogRetentionDays"), "proctoringLogRetentionDays"));
        }
        if (body.containsKey("proctoringEvidenceCleanupEnabled")) {
            s.setProctoringEvidenceCleanupEnabled(Boolean.TRUE.equals(body.get("proctoringEvidenceCleanupEnabled")));
        }
        if (body.containsKey("proctoringEvidenceCleanupDryRun")) {
            s.setProctoringEvidenceCleanupDryRun(Boolean.TRUE.equals(body.get("proctoringEvidenceCleanupDryRun")));
        }
        if (body.containsKey("proctoringEvidenceCleanupBatch")) {
            s.setProctoringEvidenceCleanupBatch(Math.max(1, Math.min(intOrThrow(
                    body.get("proctoringEvidenceCleanupBatch"), "proctoringEvidenceCleanupBatch"), 5000)));
        }
        systemSettingRepository.save(s);
        Map<String, Object> response = new java.util.LinkedHashMap<>(settingsPayload(s));
        response.put("message", "Settings saved");
        return ResponseEntity.ok(response);
    }

    private static int intOrThrow(Object raw, String field) {
        if (raw instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.valueOf(String.valueOf(raw).trim());
        } catch (NumberFormatException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must be a whole number");
        }
    }

    private static Map<String, Object> settingsPayload(SystemSetting s) {
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("enableSelfRegistration", s.getEnableSelfRegistration());
        payload.put("enableGoogleAuth", s.getEnableGoogleAuth());
        payload.put("bookingSlotCleanupHours", s.getBookingSlotCleanupHours());
        payload.put("proctoringEvidenceRetentionDays", s.getProctoringEvidenceRetentionDays());
        payload.put("proctoringLogRetentionDays", s.getProctoringLogRetentionDays());
        payload.put("proctoringEvidenceCleanupEnabled", s.getProctoringEvidenceCleanupEnabled());
        payload.put("proctoringEvidenceCleanupDryRun", s.getProctoringEvidenceCleanupDryRun());
        payload.put("proctoringEvidenceCleanupBatch", s.getProctoringEvidenceCleanupBatch());
        return payload;
    }

    // ─── Assessment Categories & Types ────────────────────────────

    @GetMapping("/assessment-categories")
    public List<AssessmentCategory> getAllCategories() {
        return categoryRepository.findAllByOrderByDisplayOrderAsc();
    }

    @GetMapping("/assessment-categories/enabled")
    public List<AssessmentCategory> getEnabledCategories() {
        return categoryRepository.findByEnabledTrueOrderByDisplayOrderAsc();
    }

    @PostMapping("/assessment-categories")
    public ResponseEntity<AssessmentCategory> createCategory(@RequestBody Map<String, Object> body) {
        String name = (String) body.get("name");
        String description = (String) body.get("description");
        Integer displayOrder = body.get("displayOrder") != null ? ((Number) body.get("displayOrder")).intValue() : 0;
        Boolean enabled = body.get("enabled") != null ? (Boolean) body.get("enabled") : true;

        if (name == null || name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category name is required");
        }
        if (categoryRepository.existsByName(name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Category already exists");
        }

        AssessmentCategory category = AssessmentCategory.builder()
                .name(name)
                .description(description)
                .displayOrder(displayOrder)
                .enabled(enabled)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(categoryRepository.save(category));
    }

    @PutMapping("/assessment-categories/{categoryId}")
    public ResponseEntity<AssessmentCategory> updateCategory(
            @PathVariable Long categoryId,
            @RequestBody Map<String, Object> body) {
        AssessmentCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));

        if (body.containsKey("name")) {
            String newName = (String) body.get("name");
            if (newName != null && !newName.isBlank() && !newName.equals(category.getName())) {
                if (categoryRepository.existsByName(newName)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Category name already exists");
                }
                category.setName(newName);
            }
        }
        if (body.containsKey("description")) {
            category.setDescription((String) body.get("description"));
        }
        if (body.containsKey("displayOrder")) {
            category.setDisplayOrder(((Number) body.get("displayOrder")).intValue());
        }
        if (body.containsKey("enabled")) {
            category.setEnabled((Boolean) body.get("enabled"));
        }

        return ResponseEntity.ok(categoryRepository.save(category));
    }

    @DeleteMapping("/assessment-categories/{categoryId}")
    public ResponseEntity<?> deleteCategory(@PathVariable Long categoryId) {
        if (!categoryRepository.existsById(categoryId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found");
        }
        // Delete the category's types first (nulling assessment type refs and
        // clearing instructor-type assignments), then null assessment category
        // refs so no FK violation occurs for assessments that used this category.
        typeRepository.findByCategory_CategoryIdOrderByDisplayOrderAsc(categoryId)
                .forEach(type -> deleteTypeQuietly(type.getTypeId()));
        assessmentRepository.findByCategory_CategoryId(categoryId)
                .forEach(assessment -> {
                    assessment.setCategory(null);
                    assessmentRepository.save(assessment);
                });
        categoryRepository.deleteById(categoryId);
        return ResponseEntity.ok(Map.of("message", "Category deleted"));
    }

    private void deleteTypeQuietly(Long typeId) {
        if (typeId == null || !typeRepository.existsById(typeId)) {
            return;
        }
        assessmentRepository.findByType_TypeId(typeId)
                .forEach(assessment -> {
                    assessment.setType(null);
                    assessmentRepository.save(assessment);
                });
        instructorTypeAssignmentRepository.deleteByType_TypeId(typeId);
        typeRepository.deleteById(typeId);
    }

    @GetMapping("/assessment-types")
    public List<AssessmentType> getAllTypes() {
        return typeRepository.findAll();
    }

    @GetMapping("/assessment-categories/{categoryId}/types")
    public List<AssessmentType> getTypesByCategory(@PathVariable Long categoryId) {
        return typeRepository.findByCategory_CategoryIdOrderByDisplayOrderAsc(categoryId);
    }

    @GetMapping("/assessment-categories/{categoryId}/types/enabled")
    public List<AssessmentType> getEnabledTypesByCategory(@PathVariable Long categoryId) {
        return typeRepository.findByCategory_CategoryIdAndEnabledTrueOrderByDisplayOrderAsc(categoryId);
    }

    @PostMapping("/assessment-categories/{categoryId}/types")
    public ResponseEntity<AssessmentType> createType(
            @PathVariable Long categoryId,
            @RequestBody Map<String, Object> body) {
        AssessmentCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));

        String name = (String) body.get("name");
        String description = (String) body.get("description");
        String configJson = (String) body.get("configJson");
        String allowedCompilers = normalizeAllowedCompilers((String) body.get("allowedCompilers"));
        Integer displayOrder = body.get("displayOrder") != null ? ((Number) body.get("displayOrder")).intValue() : 0;
        Boolean enabled = body.get("enabled") != null ? (Boolean) body.get("enabled") : true;

        if (name == null || name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Type name is required");
        }
        if (typeRepository.existsByCategory_CategoryIdAndName(categoryId, name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Type already exists in this category");
        }

        AssessmentType type = AssessmentType.builder()
                .category(category)
                .name(name)
                .description(description)
                .configJson(configJson)
                .allowedCompilers(allowedCompilers)
                .displayOrder(displayOrder)
                .enabled(enabled)
                .build();

        return ResponseEntity.status(HttpStatus.CREATED).body(typeRepository.save(type));
    }

    @PutMapping("/assessment-types/{typeId}")
    public ResponseEntity<AssessmentType> updateType(
            @PathVariable Long typeId,
            @RequestBody Map<String, Object> body) {
        AssessmentType type = typeRepository.findById(typeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type not found"));

        if (body.containsKey("name")) {
            String newName = (String) body.get("name");
            if (newName != null && !newName.isBlank() && !newName.equals(type.getName())) {
                if (typeRepository.existsByCategory_CategoryIdAndName(type.getCategory().getCategoryId(), newName)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Type name already exists in this category");
                }
                type.setName(newName);
            }
        }
        if (body.containsKey("description")) {
            type.setDescription((String) body.get("description"));
        }
        if (body.containsKey("configJson")) {
            type.setConfigJson((String) body.get("configJson"));
        }
        if (body.containsKey("allowedCompilers")) {
            type.setAllowedCompilers(normalizeAllowedCompilers((String) body.get("allowedCompilers")));
        }
        if (body.containsKey("displayOrder")) {
            type.setDisplayOrder(((Number) body.get("displayOrder")).intValue());
        }
        if (body.containsKey("enabled")) {
            type.setEnabled((Boolean) body.get("enabled"));
        }

        return ResponseEntity.ok(typeRepository.save(type));
    }

    @DeleteMapping("/assessment-types/{typeId}")
    public ResponseEntity<?> deleteType(@PathVariable Long typeId) {
        if (!typeRepository.existsById(typeId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Type not found");
        }
        deleteTypeQuietly(typeId);
        return ResponseEntity.ok(Map.of("message", "Type deleted"));
    }

    /** Normalize a comma-separated compiler list to lowercase CSV; null if blank. */
    private String normalizeAllowedCompilers(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return java.util.Arrays.stream(raw.split(","))
                .map(s -> s.trim())
                .filter(s -> !s.isEmpty())
                .map(s -> s.toLowerCase())
                .distinct()
                .collect(java.util.stream.Collectors.joining(","));
    }

    // ─── Instructor Category & Subtype Assignment Endpoints ───

    @GetMapping("/instructors/with-assigned-types")
    public List<Map<String, Object>> getInstructorsWithAssignedTypes() {
        List<User> instructors = userRepository.findByRole(User.Role.INSTRUCTOR);
        return instructors.stream().map(inst -> {
            List<Long> typeIds = instructorTypeAssignmentRepository.findAssignedTypeIdsByUserId(inst.getUserId());
            return Map.of(
                "userId", inst.getUserId(),
                "fullName", inst.getFullName(),
                "email", inst.getEmail(),
                "assignedTypeIds", typeIds
            );
        }).collect(Collectors.toList());
    }

    @GetMapping("/instructors/{instructorId}/assigned-types")
    public List<Long> getInstructorAssignedTypeIds(@PathVariable Integer instructorId) {
        return instructorTypeAssignmentRepository.findAssignedTypeIdsByUserId(instructorId);
    }

    @PutMapping("/instructors/{instructorId}/assigned-types")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<?> updateInstructorAssignedTypes(
            @PathVariable Integer instructorId,
            @RequestBody Map<String, Object> body) {
        User instructor = userRepository.findById(instructorId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Instructor user not found"));
        if (instructor.getRole() != User.Role.INSTRUCTOR && instructor.getRole() != User.Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Target user is not an Instructor");
        }

        instructorTypeAssignmentRepository.deleteByUser_UserId(instructorId);

        @SuppressWarnings("unchecked")
        List<Number> typeIds = (List<Number>) body.get("typeIds");
        if (typeIds != null && !typeIds.isEmpty()) {
            java.util.Set<Long> seen = new java.util.HashSet<>();
            for (Number num : typeIds) {
                Long typeId = num.longValue();
                if (!seen.add(typeId)) continue; // skip duplicates
                AssessmentType type = typeRepository.findById(typeId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type ID " + typeId + " not found"));
                InstructorTypeAssignment assignment = InstructorTypeAssignment.builder()
                        .user(instructor)
                        .type(type)
                        .build();
                instructorTypeAssignmentRepository.save(assignment);
            }
        }

        return ResponseEntity.ok(Map.of("message", "Instructor assigned types updated successfully"));
    }

    // ─── Course Level Management (Admin) ────────────────────────────

    @GetMapping("/courses/{courseId}/levels")
    public List<CourseLevel> getCourseLevels(@PathVariable Integer courseId) {
        return courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId);
    }

    @PostMapping("/courses/{courseId}/levels")
    public ResponseEntity<CourseLevel> createLevel(
            @PathVariable Integer courseId,
            @RequestBody CourseLevel level) {
        CourseLevel created = levelProgressionService.createLevel(courseId, level);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/levels/{levelId}")
    public ResponseEntity<CourseLevel> updateLevel(
            @PathVariable Long levelId,
            @RequestBody CourseLevel updatedData) {
        return ResponseEntity.ok(levelProgressionService.updateLevel(levelId, updatedData));
    }

    @PutMapping("/levels/{levelId}/status")
    public ResponseEntity<CourseLevel> updateLevelStatus(
            @PathVariable Long levelId,
            @RequestBody Map<String, String> body) {
        String statusStr = body.get("status");
        if (statusStr == null || statusStr.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A 'status' value is required");
        }
        CourseLevel.LevelStatus status;
        try {
            status = CourseLevel.LevelStatus.valueOf(statusStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status: " + statusStr);
        }
        return ResponseEntity.ok(levelProgressionService.updateLevelStatus(levelId, status));
    }

    @DeleteMapping("/levels/{levelId}")
    public ResponseEntity<?> deleteLevel(@PathVariable Long levelId) {
        levelProgressionService.deleteLevel(levelId);
        return ResponseEntity.ok(Map.of("message", "Level deleted successfully"));
    }
}

