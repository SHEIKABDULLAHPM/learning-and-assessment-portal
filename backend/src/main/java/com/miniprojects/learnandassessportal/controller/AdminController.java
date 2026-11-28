package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.AssessmentAttemptRepository;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.service.AdminAuditRecorder;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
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
    private final AuditEventRepository auditEventRepository;
    private final AdminAuditRecorder adminAuditRecorder;
    private final com.miniprojects.learnandassessportal.service.AdminObeService adminObeService;


    // ─── Dashboard ──────────────────────────────────────────────

    /**
     * Operational dashboard counters (ADM-12). The four legacy lifetime totals are kept
     * verbatim so existing clients keep working; the rest are the role/status/activity
     * splits an administrator needs without writing SQL. Every counter defaults to 0 on
     * an empty database (plain COUNT queries return 0, never null).
     */
    @GetMapping("/dashboard/stats")
    public Map<String, Object> getDashboardStats() {
        LocalDateTime now = com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil.nowDateTime();
        LocalDateTime todayStart = now.toLocalDate().atStartOfDay();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalUsers", userRepository.count());
        stats.put("totalCourses", courseRepository.count());
        stats.put("totalAssessments", assessmentRepository.count());
        stats.put("totalEnrollments", courseEnrollmentRepository.count());

        stats.put("activeUsers", userRepository.countByAccountStatus(User.AccountStatus.ACTIVE));
        stats.put("inactiveUsers", userRepository.countByAccountStatus(User.AccountStatus.INACTIVE));
        stats.put("students", userRepository.countByRole(User.Role.STUDENT));
        stats.put("instructors", userRepository.countByRole(User.Role.INSTRUCTOR));
        stats.put("admins", userRepository.countByRole(User.Role.ADMIN));

        stats.put("completedEnrollments", courseEnrollmentRepository.countByCompletedTrue());
        stats.put("draftAssessments", assessmentRepository.countByStatus(Assessment.AssessmentStatus.DRAFT));
        stats.put("publishedAssessments", assessmentRepository.countByStatus(Assessment.AssessmentStatus.PUBLISHED));
        stats.put("pendingResults", assessmentResultRepository.countByFinalStatus(AssessmentResult.FinalStatus.PENDING));
        stats.put("bookingsToday", studentBookingRepository.countByBookedAtBetween(todayStart, now));
        stats.put("violationsLast24h", proctoringViolationRepository.countByDetectedAtAfter(now.minusHours(24)));
        return stats;
    }

    // ─── User Management ─────────────────────────────────────────
    //
    // Serialisation contract (ADM-15): these endpoints return the masked User entity, so
    // phone / roll number / program / year / semester / employeeId / designation are
    // deliberately absent. The academic detail is served by the Student Management DTOs
    // (/admin/students/{id} and friends) and by /profile/me. Do not "fix" the masking by
    // widening this serialisation — add a DTO if a screen genuinely needs more.

    /** Shared server-side email shape; the client mirror lives in frontend/src/features/auth/schemas.js. */
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+'\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$");

    /**
     * Paginated, server-filtered user list (ADM-08). Search matches name or email
     * (case-insensitive) and role/status are exact. The page size is clamped to 1..200
     * so a single request can never put the whole user table on the request thread.
     */
    @GetMapping("/users")
    public Page<User> getAllUsers(
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "25") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String accountStatus,
            @RequestParam(required = false) String department,
            @RequestParam(required = false, defaultValue = "newest") String sort) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 200);
        User.Role roleFilter = blankToNull(role) == null ? null : parseRole(role);
        User.AccountStatus statusFilter = blankToNull(accountStatus) == null ? null : parseAccountStatus(accountStatus);
        String deptFilter = blankToNull(department);

        Sort sortOrder = switch (sort == null ? "newest" : sort.toLowerCase(Locale.ROOT)) {
            case "oldest" -> Sort.by(Sort.Direction.ASC, "userId");
            case "name_asc" -> Sort.by(Sort.Direction.ASC, "fullName");
            case "name_desc" -> Sort.by(Sort.Direction.DESC, "fullName");
            case "email_asc" -> Sort.by(Sort.Direction.ASC, "email");
            case "email_desc" -> Sort.by(Sort.Direction.DESC, "email");
            default -> Sort.by(Sort.Direction.DESC, "userId");
        };

        return userRepository.findAllFiltered(
                blankToNull(search), roleFilter, statusFilter, deptFilter,
                PageRequest.of(safePage, safeSize, sortOrder));
    }

    @GetMapping("/users/departments")
    public List<String> getDepartments() {
        return userRepository.findDistinctDepartments();
    }

    @GetMapping("/users/{userId}")
    public User getUser(@PathVariable Integer userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    @PostMapping("/users")
    public ResponseEntity<User> createUser(@RequestBody Map<String, String> body) {
        // ADM-10: unknown fields used to be dropped silently (authId, accountStatus, ...),
        // which reads as success while nothing was stored. Reject them and say what is
        // supported instead.
        rejectUnsupportedFields(body, "fullName", "email", "password", "role");

        String fullName = trimToNull(body.get("fullName"));
        String email = normalizeEmail(body.get("email"));
        String password = body.get("password");
        String roleStr = body.get("role");

        if (fullName == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "fullName is required");
        }
        if (email == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "email is required");
        }
        validateEmail(email);
        validatePassword(password);
        if (blankToNull(roleStr) == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "role is required");
        }

        if (userRepository.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already in use");
        }

        User.Role role = parseRole(roleStr);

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
        adminAuditRecorder.record("USER", saved.getUserId(), "USER_CREATED", null, userSnapshot(saved));
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/users/{userId}")
    public User updateUser(@PathVariable Integer userId,
                           @RequestBody Map<String, String> body,
                           @AuthenticationPrincipal UserDetails userDetails) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        rejectUnsupportedFields(body, "fullName", "email", "role", "accountStatus", "password");

        Map<String, Object> before = userSnapshot(user);

        User.Role newRole = user.getRole();
        User.AccountStatus newStatus = user.getAccountStatus();
        if (body.containsKey("role")) {
            newRole = parseRole(body.get("role"));
        }
        if (body.containsKey("accountStatus")) {
            newStatus = parseAccountStatus(body.get("accountStatus"));
        }

        // ADM-02: never let the platform lose its ability to administer itself. The check
        // runs before any field is touched so a rejected request changes nothing.
        boolean targetIsActiveAdmin = user.getRole() == User.Role.ADMIN
                && user.getAccountStatus() == User.AccountStatus.ACTIVE;
        boolean losesAdmin = targetIsActiveAdmin
                && (newRole != User.Role.ADMIN || newStatus != User.AccountStatus.ACTIVE);
        if (losesAdmin) {
            assertAnotherActiveAdmin("demote or deactivate this administrator");
        }

        if (body.containsKey("fullName")) {
            String fullName = trimToNull(body.get("fullName"));
            if (fullName == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "fullName cannot be blank");
            }
            user.setFullName(fullName);
        }
        if (body.containsKey("email")) {
            String email = normalizeEmail(body.get("email"));
            if (email == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "email cannot be blank");
            }
            validateEmail(email);
            // ADM-09: a duplicate email is a conflict, not a generic constraint failure.
            userRepository.findByEmail(email)
                    .filter(existing -> !existing.getUserId().equals(userId))
                    .ifPresent(existing -> {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already in use");
                    });
            user.setEmail(email);
        }
        user.setRole(newRole);
        user.setAccountStatus(newStatus);
        if (body.containsKey("password")) {
            String password = body.get("password");
            validatePassword(password);
            user.setPasswordHash(passwordEncoder.encode(password));
        }

        User saved = userRepository.save(user);
        adminAuditRecorder.record("USER", userId, "USER_UPDATED", before, userSnapshot(saved),
                userDetails == null ? null : "Updated by " + userDetails.getUsername());
        return saved;
    }

    @DeleteMapping("/users/{userId}")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<?> deleteUser(@PathVariable Integer userId,
                                        @AuthenticationPrincipal UserDetails userDetails) {
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        // ADM-02: refuse self-deletion and the destruction of the last active admin.
        Integer actorId = resolveActorId(userDetails);
        if (actorId != null && actorId.equals(userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You cannot delete your own account. Ask another administrator to do it.");
        }
        if (target.getRole() == User.Role.ADMIN && target.getAccountStatus() == User.AccountStatus.ACTIVE) {
            assertAnotherActiveAdmin("delete this administrator");
        }

        // ADM-01: courses.instructor_id and assessments.instructor_id are NOT NULL, so
        // "detach then delete" could never work — MySQL rejects the UPDATE (1048) and the
        // whole cascade rolls back. Refuse up front with the exact records in the way.
        List<Course> ownedCourses = courseRepository.findByInstructor_UserId(userId);
        List<Assessment> ownedAssessments = assessmentRepository.findByInstructor_UserId(userId);
        if (!ownedCourses.isEmpty() || !ownedAssessments.isEmpty()) {
            String titles = ownedCourses.stream()
                    .limit(5)
                    .map(course -> "\"" + course.getTitle() + "\" (#" + course.getCourseId() + ")")
                    .collect(Collectors.joining(", "));
            if (ownedCourses.size() > 5) {
                titles = titles + ", …";
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This user still owns " + ownedCourses.size() + " course(s) and "
                            + ownedAssessments.size() + " assessment(s). Reassign or delete those records "
                            + "first — deleting the account now would orphan them. Courses in the way: "
                            + (titles.isEmpty() ? "(none)" : titles));
        }

        cascadeDeleteUser(target, actorId);
        return ResponseEntity.ok(Map.of("message", "User deleted successfully"));
    }

    @PostMapping("/users/bulk-delete")
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<?> bulkDeleteUsers(@RequestBody Map<String, List<Integer>> payload,
                                             @AuthenticationPrincipal UserDetails userDetails) {
        List<Integer> userIds = payload != null ? payload.get("userIds") : null;
        if (userIds == null || userIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No user IDs provided for deletion");
        }

        List<Integer> uniqueIds = userIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (uniqueIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No valid user IDs provided for deletion");
        }

        Integer actorId = resolveActorId(userDetails);
        long activeAdmins = userRepository.countByRoleAndAccountStatus(User.Role.ADMIN, User.AccountStatus.ACTIVE);
        long activeAdminsToDelete = 0;

        List<User> targetsToDelete = new ArrayList<>();
        List<Integer> deletedUserIds = new ArrayList<>();
        List<Map<String, Object>> failed = new ArrayList<>();

        for (Integer id : uniqueIds) {
            if (actorId != null && actorId.equals(id)) {
                failed.add(Map.of("userId", id, "reason", "You cannot delete your own account"));
                continue;
            }

            var userOpt = userRepository.findById(id);
            if (userOpt.isEmpty()) {
                failed.add(Map.of("userId", id, "reason", "User not found"));
                continue;
            }
            User user = userOpt.get();

            if (user.getRole() == User.Role.ADMIN && user.getAccountStatus() == User.AccountStatus.ACTIVE) {
                if (activeAdmins - activeAdminsToDelete <= 1) {
                    failed.add(Map.of("userId", id, "reason", "Cannot delete the last active administrator"));
                    continue;
                }
                activeAdminsToDelete++;
            }

            List<Course> ownedCourses = courseRepository.findByInstructor_UserId(id);
            List<Assessment> ownedAssessments = assessmentRepository.findByInstructor_UserId(id);
            if (!ownedCourses.isEmpty() || !ownedAssessments.isEmpty()) {
                failed.add(Map.of("userId", id, "reason", "User still owns " + ownedCourses.size()
                        + " course(s) and " + ownedAssessments.size() + " assessment(s)"));
                continue;
            }

            targetsToDelete.add(user);
        }

        for (User target : targetsToDelete) {
            cascadeDeleteUser(target, actorId);
            deletedUserIds.add(target.getUserId());
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deletedCount", deletedUserIds.size());
        result.put("deletedUserIds", deletedUserIds);
        result.put("failedCount", failed.size());
        result.put("failed", failed);

        String message;
        if (failed.isEmpty()) {
            message = "Successfully deleted " + deletedUserIds.size() + " user(s)";
        } else if (deletedUserIds.isEmpty()) {
            message = "Failed to delete selected user(s): " + failed.get(0).get("reason");
        } else {
            message = "Deleted " + deletedUserIds.size() + " user(s). " + failed.size() + " could not be deleted.";
        }
        result.put("message", message);

        return ResponseEntity.ok(result);
    }

    private void cascadeDeleteUser(User target, Integer actorId) {
        Integer userId = target.getUserId();
        Map<String, Object> before = userSnapshot(target);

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
        // Owned courses/assessments were refused above (their instructor_id is NOT NULL),
        // so there is nothing to detach here — only the account row itself is deleted.
        userRepository.deleteById(userId);
        adminAuditRecorder.record("USER", userId, "USER_DELETED", before, null,
                "Account removed; dependent student records cascaded");
    }

    /**
     * ADM-02 last-administrator invariant. Called only when the operation would remove an
     * ACTIVE admin, so {@code count <= 1} means "this is the last one".
     */
    private void assertAnotherActiveAdmin(String attemptedAction) {
        long activeAdmins = userRepository.countByRoleAndAccountStatus(
                User.Role.ADMIN, User.AccountStatus.ACTIVE);
        if (activeAdmins <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot " + attemptedAction + ": this is the last active administrator. "
                            + "Promote another user to ADMIN first.");
        }
    }

    private Integer resolveActorId(UserDetails userDetails) {
        if (userDetails == null || userDetails.getUsername() == null) {
            return null;
        }
        return userRepository.findByEmail(userDetails.getUsername())
                .map(User::getUserId)
                .orElse(null);
    }

    private static Map<String, Object> userSnapshot(User user) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("userId", user.getUserId());
        snapshot.put("email", user.getEmail());
        snapshot.put("fullName", user.getFullName());
        snapshot.put("role", user.getRole() == null ? null : user.getRole().name());
        snapshot.put("accountStatus", user.getAccountStatus() == null ? null : user.getAccountStatus().name());
        return snapshot;
    }

    private static void rejectUnsupportedFields(Map<String, String> body, String... allowedFields) {
        Set<String> allowed = Set.of(allowedFields);
        List<String> unsupported = body.keySet().stream()
                .filter(key -> !allowed.contains(key))
                .toList();
        if (!unsupported.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unsupported field(s): " + String.join(", ", unsupported)
                            + ". Supported fields: " + String.join(", ", allowedFields));
        }
    }

    private static void validateEmail(String email) {
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "email must be a valid address, e.g. name@example.com");
        }
    }

    private static void validatePassword(String password) {
        if (password == null || password.length() < 8
                || !password.matches(".*[A-Z].*") || !password.matches(".*\\d.*")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Password must be at least 8 characters with at least one uppercase letter and one digit");
        }
    }

    private static String normalizeEmail(String raw) {
        String trimmed = trimToNull(raw);
        return trimmed == null ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    private static String trimToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String blankToNull(String raw) {
        return trimToNull(raw);
    }

    private static User.Role parseRole(String raw) {
        try {
            return User.Role.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException ex) {
            // ADM-11: never surface the Java class name to a caller.
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "role must be one of " + Arrays.stream(User.Role.values())
                            .map(Enum::name).collect(Collectors.joining(", ")));
        }
    }

    private static User.AccountStatus parseAccountStatus(String raw) {
        try {
            return User.AccountStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "accountStatus must be one of " + Arrays.stream(User.AccountStatus.values())
                            .map(Enum::name).collect(Collectors.joining(", ")));
        }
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
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("courseId", courseId);
        before.put("instructor", course.getInstructor() == null ? null : course.getInstructor().getEmail());
        course.setInstructor(instructor);
        Course saved = courseRepository.save(course);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("courseId", courseId);
        after.put("instructor", instructor.getEmail());
        adminAuditRecorder.record("COURSE", courseId, "COURSE_REASSIGNED", before, after,
                "Owner changed via the Admin console");
        return ResponseEntity.ok(saved);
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

    /**
     * Admin-managed enrollment (ADM-04). The row alone was not enough: self-enrollment
     * also initialises the student's level progression, so an admin-enrolled student
     * used to have ZERO {@code level_progress} rows — every level read as locked, the
     * level-summary reported {@code totalStudents: 0}, and the student never appeared in
     * Student Management. The same initialiser runs here, so both doors into a course
     * produce the same progression state.
     */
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
        CourseEnrollment saved = courseEnrollmentRepository.save(enrollment);

        // Same initialiser the self-enroll path uses (CourseController#enrollMe).
        if (courseLevelRepository.countByCourse_CourseId(courseId) > 0) {
            levelProgressionService.initializeCourseProgress(courseId, studentId);
        }

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("courseId", courseId);
        after.put("studentId", studentId);
        after.put("studentEmail", student.getEmail());
        adminAuditRecorder.record("ENROLLMENT", saved.getEnrollmentId(), "STUDENT_ENROLLED", null, after,
                "Admin enrolled the student");
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @DeleteMapping("/courses/{courseId}/enroll/{studentId}")
    public ResponseEntity<?> unenrollStudent(
            @PathVariable Integer courseId,
            @PathVariable Integer studentId) {
        CourseEnrollment enrollment = courseEnrollmentRepository
                .findByCourse_CourseIdAndStudent_UserId(courseId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Enrollment not found"));
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("courseId", courseId);
        before.put("studentId", studentId);
        before.put("studentEmail", enrollment.getStudent() == null ? null : enrollment.getStudent().getEmail());
        courseEnrollmentRepository.delete(enrollment);
        adminAuditRecorder.record("ENROLLMENT", enrollment.getEnrollmentId(), "STUDENT_UNENROLLED",
                before, null, "Admin removed the enrollment");
        return ResponseEntity.ok(Map.of("message", "Student unenrolled successfully"));
    }

    // ─── Level-wise Enrollment (Admin) ─────────────────────────

    /**
     * Level-wise enrollment summary for a course: for each level, the count of
     * enrolled students and how many have reached each status.
     *
     * <p>ADM-14: this used to hydrate every {@link LevelProgress} row of every level
     * (each dragging its student and level associations) just to count four statuses —
     * on a 5-level course with 1000 students that is 5000 entity graphs for eight
     * numbers per level. The counts now come from one grouped projection.</p>
     */
    @GetMapping("/courses/{courseId}/level-summary")
    public List<Map<String, Object>> getLevelWiseSummary(@PathVariable Integer courseId) {
        List<CourseLevel> levels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId);
        if (levels.isEmpty()) {
            return List.of();
        }
        List<Long> levelIds = levels.stream().map(CourseLevel::getLevelId).toList();
        Map<Long, Map<LevelProgress.LevelOverallStatus, Long>> countsByLevel = new java.util.HashMap<>();
        for (Object[] row : levelProgressRepository.countStatusByLevelIds(levelIds)) {
            Long levelId = (Long) row[0];
            LevelProgress.LevelOverallStatus status = (LevelProgress.LevelOverallStatus) row[1];
            Long count = (Long) row[2];
            countsByLevel.computeIfAbsent(levelId, key -> new java.util.EnumMap<>(LevelProgress.LevelOverallStatus.class))
                    .merge(status, count, Long::sum);
        }

        List<Map<String, Object>> result = new java.util.ArrayList<>();
        for (CourseLevel level : levels) {
            Map<LevelProgress.LevelOverallStatus, Long> counts = countsByLevel.getOrDefault(
                    level.getLevelId(), java.util.Collections.emptyMap());
            long total = counts.values().stream().mapToLong(Long::longValue).sum();
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("levelId", level.getLevelId());
            entry.put("levelNumber", level.getLevelNumber());
            entry.put("title", level.getTitle());
            entry.put("status", level.getStatus().name());
            entry.put("totalStudents", total);
            entry.put("completed", counts.getOrDefault(LevelProgress.LevelOverallStatus.COMPLETED, 0L));
            entry.put("inProgress", counts.getOrDefault(LevelProgress.LevelOverallStatus.IN_PROGRESS, 0L));
            entry.put("locked", counts.getOrDefault(LevelProgress.LevelOverallStatus.LOCKED, 0L));
            entry.put("failed", counts.getOrDefault(LevelProgress.LevelOverallStatus.FAILED, 0L));
            result.add(entry);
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

    /**
     * System settings (ADM-05 / ADM-06).
     *
     * <p><b>Typing.</b> Every key accepts only its documented shape. Booleans take a JSON
     * boolean or the strings {@code "true"} / {@code "false"} (case-insensitive); numbers
     * take a JSON integer or an integer string. Anything else answers <b>400</b> naming the
     * key. Previously a string for {@code enableSelfRegistration} threw a
     * {@code ClassCastException} → 500, and {@code Boolean.TRUE.equals("true")} silently
     * stored <b>false</b> for the evidence flags — the operator saw "saved" and the setting
     * had flipped the wrong way.</p>
     *
     * <p><b>Ranges are hard bounds, not silent clamps.</b> A rejected value changes nothing
     * and says so; the caller never believes a number that was quietly rewritten. The
     * bounds are the ones the retention/cleanup code can actually honour:
     * {@code bookingSlotCleanupHours 0..8760} (0 disables the sweep),
     * {@code proctoringEvidenceRetentionDays 1..3650} (0 would strip evidence the moment
     * it is captured, so it is refused), {@code proctoringLogRetentionDays 0..3650}
     * (0 is the documented "keep log rows forever" opt-out),
     * {@code proctoringEvidenceCleanupBatch 1..5000}.</p>
     *
     * <p><b>Unknown keys are rejected</b> instead of being dropped, so a typo cannot look
     * like a successful save.</p>
     */
    @PutMapping("/settings")
    public ResponseEntity<?> updateSettings(@RequestBody Map<String, Object> body) {
        Set<String> supported = Set.of(
                "enableSelfRegistration",
                "enableGoogleAuth",
                "bookingSlotCleanupHours",
                "proctoringEvidenceRetentionDays",
                "proctoringLogRetentionDays",
                "proctoringEvidenceCleanupEnabled",
                "proctoringEvidenceCleanupDryRun",
                "proctoringEvidenceCleanupBatch");
        List<String> unsupported = body.keySet().stream()
                .filter(key -> !supported.contains(key))
                .toList();
        if (!unsupported.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Unsupported setting(s): " + String.join(", ", unsupported)
                            + ". Supported settings: " + String.join(", ", supported.stream().sorted().toList()));
        }

        SystemSetting s = systemSettingRepository.findById(1)
                .orElseGet(() -> systemSettingRepository.save(new SystemSetting()));
        Map<String, Object> before = settingsPayload(s);

        if (body.containsKey("enableSelfRegistration")) {
            s.setEnableSelfRegistration(asBoolean(body.get("enableSelfRegistration"), "enableSelfRegistration"));
        }
        if (body.containsKey("enableGoogleAuth")) {
            s.setEnableGoogleAuth(asBoolean(body.get("enableGoogleAuth"), "enableGoogleAuth"));
        }
        if (body.containsKey("bookingSlotCleanupHours")) {
            s.setBookingSlotCleanupHours(intInRange(
                    body.get("bookingSlotCleanupHours"), "bookingSlotCleanupHours", 0, 8760));
        }
        // --- Proctoring evidence retention (authoritative; see EvidenceRetentionService) ---
        if (body.containsKey("proctoringEvidenceRetentionDays")) {
            s.setProctoringEvidenceRetentionDays(intInRange(
                    body.get("proctoringEvidenceRetentionDays"), "proctoringEvidenceRetentionDays", 1, 3650));
        }
        if (body.containsKey("proctoringLogRetentionDays")) {
            // 0 is a deliberate, documented opt-out ("keep log rows forever") — negative
            // values are not, so the range starts at 0 rather than 1.
            s.setProctoringLogRetentionDays(intInRange(
                    body.get("proctoringLogRetentionDays"), "proctoringLogRetentionDays", 0, 3650));
        }
        if (body.containsKey("proctoringEvidenceCleanupEnabled")) {
            s.setProctoringEvidenceCleanupEnabled(asBoolean(
                    body.get("proctoringEvidenceCleanupEnabled"), "proctoringEvidenceCleanupEnabled"));
        }
        if (body.containsKey("proctoringEvidenceCleanupDryRun")) {
            s.setProctoringEvidenceCleanupDryRun(asBoolean(
                    body.get("proctoringEvidenceCleanupDryRun"), "proctoringEvidenceCleanupDryRun"));
        }
        if (body.containsKey("proctoringEvidenceCleanupBatch")) {
            s.setProctoringEvidenceCleanupBatch(intInRange(
                    body.get("proctoringEvidenceCleanupBatch"), "proctoringEvidenceCleanupBatch", 1, 5000));
        }
        systemSettingRepository.save(s);
        Map<String, Object> after = settingsPayload(s);
        adminAuditRecorder.record("SYSTEM_SETTINGS", 1, "SETTINGS_UPDATED", before, after,
                "System settings changed via the Admin console");

        Map<String, Object> response = new LinkedHashMap<>(after);
        response.put("message", "Settings saved");
        return ResponseEntity.ok(response);
    }

    /** Strict boolean (ADM-05): JSON boolean, or the strings "true"/"false". */
    private static boolean asBoolean(Object raw, String field) {
        if (raw instanceof Boolean value) {
            return value;
        }
        if (raw instanceof String text) {
            String normalized = text.trim();
            if ("true".equalsIgnoreCase(normalized)) {
                return true;
            }
            if ("false".equalsIgnoreCase(normalized)) {
                return false;
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                field + " must be true or false");
    }

    /**
     * Strict ranged integer (ADM-06). Out-of-range values are refused, never clamped —
     * a silently clamped retention could delete evidence far earlier than the operator
     * believed they had configured.
     */
    private static int intInRange(Object raw, String field, int min, int max) {
        int value;
        if (raw instanceof Number number) {
            if (number.doubleValue() != Math.rint(number.doubleValue())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must be a whole number");
            }
            value = number.intValue();
        } else if (raw instanceof String text) {
            try {
                value = Integer.parseInt(text.trim());
            } catch (NumberFormatException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must be a whole number");
            }
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must be a whole number");
        }
        if (value < min || value > max) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    field + " must be between " + min + " and " + max + " (received " + value + ")");
        }
        return value;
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
        Boolean enabled = body.get("enabled") != null ? asBoolean(body.get("enabled"), "enabled") : true;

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

        AssessmentCategory saved = categoryRepository.save(category);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("categoryId", saved.getCategoryId());
        after.put("name", saved.getName());
        after.put("enabled", saved.getEnabled());
        adminAuditRecorder.record("ASSESSMENT_CATEGORY", saved.getCategoryId(), "CATEGORY_CREATED", null, after);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/assessment-categories/{categoryId}")
    public ResponseEntity<AssessmentCategory> updateCategory(
            @PathVariable Long categoryId,
            @RequestBody Map<String, Object> body) {
        AssessmentCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
        String nameBefore = category.getName();
        Boolean enabledBefore = category.getEnabled();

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
            category.setEnabled(asBoolean(body.get("enabled"), "enabled"));
        }

        AssessmentCategory saved = categoryRepository.save(category);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("categoryId", saved.getCategoryId());
        after.put("name", saved.getName());
        after.put("enabled", saved.getEnabled());
        adminAuditRecorder.record("ASSESSMENT_CATEGORY", saved.getCategoryId(), "CATEGORY_UPDATED",
                Map.of("name", nameBefore, "enabled", enabledBefore), after);
        return ResponseEntity.ok(saved);
    }

    /**
     * Pre-delete impact for a category (ADM-13). Deleting a category is not a local
     * change: its types go with it, every instructor assignment to those types is
     * dropped, and every assessment that used the category <em>or</em> one of its types
     * is detached — which silently moves the paper back to the generic/untyped
     * behaviour. The Admin UI calls this first so the confirmation can state the real
     * numbers instead of "are you sure?".
     */
    @GetMapping("/assessment-categories/{categoryId}/delete-impact")
    public Map<String, Object> getCategoryDeleteImpact(@PathVariable Long categoryId) {
        AssessmentCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
        List<AssessmentType> types = typeRepository.findByCategory_CategoryIdOrderByDisplayOrderAsc(categoryId);
        List<Long> typeIds = types.stream().map(AssessmentType::getTypeId).toList();

        Set<Long> affectedAssessmentIds = new java.util.LinkedHashSet<>();
        assessmentRepository.findByCategory_CategoryId(categoryId)
                .forEach(a -> affectedAssessmentIds.add(a.getAssessmentId()));
        long assignmentsDropped = 0;
        for (Long typeId : typeIds) {
            assessmentRepository.findByType_TypeId(typeId)
                    .forEach(a -> affectedAssessmentIds.add(a.getAssessmentId()));
            assignmentsDropped += instructorTypeAssignmentRepository.countByType_TypeId(typeId);
        }

        Map<String, Object> impact = new LinkedHashMap<>();
        impact.put("categoryId", category.getCategoryId());
        impact.put("name", category.getName());
        impact.put("typesDeleted", typeIds.size());
        impact.put("assessmentsDetached", affectedAssessmentIds.size());
        impact.put("instructorAssignmentsDropped", assignmentsDropped);
        impact.put("message", "Deleting this category also deletes its " + typeIds.size()
                + " type(s), detaches " + affectedAssessmentIds.size()
                + " assessment(s) and drops " + assignmentsDropped
                + " instructor type assignment(s). Re-send with ?confirm=true to proceed.");
        return impact;
    }

    @DeleteMapping("/assessment-categories/{categoryId}")
    public ResponseEntity<?> deleteCategory(@PathVariable Long categoryId,
                                            @RequestParam(required = false) Boolean confirm) {
        AssessmentCategory category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));

        // ADM-13: require an explicit confirmation. The impact is reported in the 409 so
        // even a scripted caller learns what it was about to destroy.
        Map<String, Object> impact = getCategoryDeleteImpact(categoryId);
        if (!Boolean.TRUE.equals(confirm)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    impact.get("message") + " Nothing was changed.");
        }

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("categoryId", category.getCategoryId());
        before.put("name", category.getName());
        before.put("typesDeleted", impact.get("typesDeleted"));
        before.put("assessmentsDetached", impact.get("assessmentsDetached"));
        before.put("instructorAssignmentsDropped", impact.get("instructorAssignmentsDropped"));

        // Delete the category's types first (nulling assessment type refs and
        // clearing instructor-type assignments), then null assessment category
        // refs so no FK violation occurs for assessments that used this category.
        typeRepository.findByCategory_CategoryIdOrderByDisplayOrderAsc(categoryId)
                .forEach(type -> deleteTypeQuietly(type.getTypeId(), true));
        assessmentRepository.findByCategory_CategoryId(categoryId)
                .forEach(assessment -> {
                    assessment.setCategory(null);
                    assessmentRepository.save(assessment);
                });
        categoryRepository.deleteById(categoryId);
        adminAuditRecorder.record("ASSESSMENT_CATEGORY", categoryId, "CATEGORY_DELETED",
                before, null, String.valueOf(impact.get("message")));
        return ResponseEntity.ok(Map.of("message", "Category deleted"));
    }

    private void deleteTypeQuietly(Long typeId) {
        deleteTypeQuietly(typeId, false);
    }

    /**
     * @param partOfCategoryDelete when the type is removed because its category is being
     *                             deleted, the category-level audit row already carries
     *                             the aggregate — otherwise the cascade would write one
     *                             row per type plus one for the category.
     */
    private void deleteTypeQuietly(Long typeId, boolean partOfCategoryDelete) {
        if (typeId == null || !typeRepository.existsById(typeId)) {
            return;
        }
        AssessmentType type = typeRepository.findById(typeId).orElse(null);
        Map<String, Object> before = null;
        if (type != null) {
            before = new LinkedHashMap<>();
            before.put("typeId", type.getTypeId());
            before.put("name", type.getName());
            before.put("categoryId", type.getCategory() == null ? null : type.getCategory().getCategoryId());
        }
        assessmentRepository.findByType_TypeId(typeId)
                .forEach(assessment -> {
                    assessment.setType(null);
                    assessmentRepository.save(assessment);
                });
        instructorTypeAssignmentRepository.deleteByType_TypeId(typeId);
        typeRepository.deleteById(typeId);
        if (!partOfCategoryDelete) {
            adminAuditRecorder.record("ASSESSMENT_TYPE", typeId, "TYPE_DELETED", before, null,
                    "Assessment type removed; dependent assessments were detached from it");
        }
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
        Boolean enabled = body.get("enabled") != null ? asBoolean(body.get("enabled"), "enabled") : true;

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

        AssessmentType saved = typeRepository.save(type);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("typeId", saved.getTypeId());
        after.put("name", saved.getName());
        after.put("categoryId", categoryId);
        after.put("enabled", saved.getEnabled());
        after.put("allowedCompilers", saved.getAllowedCompilers());
        adminAuditRecorder.record("ASSESSMENT_TYPE", saved.getTypeId(), "TYPE_CREATED", null, after);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/assessment-types/{typeId}")
    public ResponseEntity<AssessmentType> updateType(
            @PathVariable Long typeId,
            @RequestBody Map<String, Object> body) {
        AssessmentType type = typeRepository.findById(typeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type not found"));
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("name", type.getName());
        before.put("enabled", type.getEnabled());
        before.put("allowedCompilers", type.getAllowedCompilers());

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
            type.setEnabled(asBoolean(body.get("enabled"), "enabled"));
        }

        AssessmentType saved = typeRepository.save(type);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("name", saved.getName());
        after.put("enabled", saved.getEnabled());
        after.put("allowedCompilers", saved.getAllowedCompilers());
        adminAuditRecorder.record("ASSESSMENT_TYPE", typeId, "TYPE_UPDATED", before, after);
        return ResponseEntity.ok(saved);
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

        List<Long> before = instructorTypeAssignmentRepository.findAssignedTypeIdsByUserId(instructorId);

        instructorTypeAssignmentRepository.deleteByUser_UserId(instructorId);

        @SuppressWarnings("unchecked")
        List<Number> typeIds = (List<Number>) body.get("typeIds");
        List<Long> assigned = new java.util.ArrayList<>();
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
                assigned.add(typeId);
            }
        }

        adminAuditRecorder.record("USER", instructorId, "INSTRUCTOR_TYPES_UPDATED",
                Map.of("typeIds", before), Map.of("typeIds", assigned),
                "Which assessment types this instructor may author");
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
        adminAuditRecorder.record("COURSE_LEVEL", created.getLevelId(), "LEVEL_CREATED", null,
                levelSnapshot(created), "Level created for course " + courseId);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/levels/{levelId}")
    public ResponseEntity<CourseLevel> updateLevel(
            @PathVariable Long levelId,
            @RequestBody CourseLevel updatedData) {
        Map<String, Object> before = courseLevelRepository.findById(levelId)
                .map(AdminController::levelSnapshot).orElse(null);
        CourseLevel updated = levelProgressionService.updateLevel(levelId, updatedData);
        adminAuditRecorder.record("COURSE_LEVEL", levelId, "LEVEL_UPDATED", before,
                levelSnapshot(updated));
        return ResponseEntity.ok(updated);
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
        Map<String, Object> before = courseLevelRepository.findById(levelId)
                .map(AdminController::levelSnapshot).orElse(null);
        CourseLevel updated = levelProgressionService.updateLevelStatus(levelId, status);
        adminAuditRecorder.record("COURSE_LEVEL", levelId, "LEVEL_STATUS_UPDATED", before,
                levelSnapshot(updated), "Publish state changed to " + status.name());
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/levels/{levelId}")
    public ResponseEntity<?> deleteLevel(@PathVariable Long levelId) {
        Map<String, Object> before = courseLevelRepository.findById(levelId)
                .map(AdminController::levelSnapshot).orElse(null);
        levelProgressionService.deleteLevel(levelId);
        adminAuditRecorder.record("COURSE_LEVEL", levelId, "LEVEL_DELETED", before, null,
                "Level removed; dependent learning/assessment records were cascaded");
        return ResponseEntity.ok(Map.of("message", "Level deleted successfully"));
    }

    private static Map<String, Object> levelSnapshot(CourseLevel level) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("levelId", level.getLevelId());
        snapshot.put("levelNumber", level.getLevelNumber());
        snapshot.put("title", level.getTitle());
        snapshot.put("status", level.getStatus() == null ? null : level.getStatus().name());
        return snapshot;
    }

    // ─── OBE Taxonomy (Program Outcomes & Bloom Levels) ─────────

    /**
     * Phase 3 Admin OBE administration. Program outcomes are the institution-wide
     * outcome vocabulary a course learning outcome maps into; Bloom levels are the
     * seeded reference list an objective is tagged with. Both reads intentionally
     * include inactive rows — this is the management surface, so a retired outcome
     * must stay visible and re-activatable. The course-facing reads filter to active
     * rows only (see {@code CourseObeReadService}).
     *
     * <p>Deleting a program outcome that a CLO still maps to is refused with a counted
     * 409 rather than letting the V095 {@code ON DELETE CASCADE} silently drop those
     * mappings.</p>
     */
    @GetMapping("/obe/program-outcomes")
    public List<com.miniprojects.learnandassessportal.dto.obe.ProgramOutcomeResponse> getProgramOutcomes() {
        return adminObeService.listProgramOutcomes();
    }

    @PostMapping("/obe/program-outcomes")
    public ResponseEntity<com.miniprojects.learnandassessportal.dto.obe.ProgramOutcomeResponse>
    createProgramOutcome(
            @jakarta.validation.Valid @RequestBody
            com.miniprojects.learnandassessportal.dto.obe.ProgramOutcomeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(adminObeService.createProgramOutcome(request));
    }

    @PutMapping("/obe/program-outcomes/{poId}")
    public com.miniprojects.learnandassessportal.dto.obe.ProgramOutcomeResponse updateProgramOutcome(
            @PathVariable Long poId,
            @jakarta.validation.Valid @RequestBody
            com.miniprojects.learnandassessportal.dto.obe.ProgramOutcomeRequest request) {
        return adminObeService.updateProgramOutcome(poId, request);
    }

    @DeleteMapping("/obe/program-outcomes/{poId}")
    public ResponseEntity<Map<String, Object>> deleteProgramOutcome(@PathVariable Long poId) {
        adminObeService.deleteProgramOutcome(poId);
        return ResponseEntity.ok(Map.of("message", "Program outcome deleted successfully"));
    }

    @GetMapping("/obe/bloom-levels")
    public List<com.miniprojects.learnandassessportal.dto.obe.BloomLevelResponse> getBloomLevels() {
        return adminObeService.listBloomLevels();
    }

    // ─── Audit Trail (ADM-03 read path) ─────────────────────────

    /**
     * Paged, filtered audit trail for the Admin console (ADM-03).
     *
     * <p>The mutating Admin endpoints {enroll, unenroll, user CRUD, settings, category/type
     * CRUD, course assignment, instructor type assignment, level CRUD} write one row each
     * through {@link AdminAuditRecorder}; this is how an operator reads them back. Rows are
     * written {@code afterCommit}, so a failed mutation leaves no "it happened" trace.</p>
     *
     * <p>Returns a projection rather than the entity: {@code beforeState}/{@code afterState}
     * are {@code @JsonIgnore}d on {@link AuditEvent} to keep change history out of
     * incidental payloads, but an auditor explicitly reading the trail must see them.</p>
     */
    @GetMapping("/audit-events")
    public Page<Map<String, Object>> getAuditEvents(
            @RequestParam(required = false) String actor,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "50") int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 200);
        Page<AuditEvent> events = auditEventRepository.search(
                blankToNull(actor),
                blankToNull(action),
                blankToNull(targetType),
                blankToNull(targetId),
                from,
                to,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "occurredAt")));
        return events.map(AdminController::auditEventView);
    }

    private static Map<String, Object> auditEventView(AuditEvent event) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("id", event.getId());
        view.put("occurredAt", event.getOccurredAt());
        view.put("actorEmail", event.getActorEmail());
        view.put("actorRole", event.getActorRole());
        view.put("action", event.getAction());
        view.put("targetType", event.getTargetType());
        view.put("targetId", event.getTargetId());
        view.put("beforeState", event.getBeforeState());
        view.put("afterState", event.getAfterState());
        view.put("justification", event.getJustification());
        view.put("ipAddress", event.getIpAddress());
        return view;
    }
}

