package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.service.AuditLogService;
import com.miniprojects.learnandassessportal.service.LevelProgressionService;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Instructor API for level-wise course management.
 * Instructors can view student progress, review reattempt requests, and manage levels
 * for courses they own.
 */
@RestController
@RequestMapping("/api/instructor/levels")
@RequiredArgsConstructor
public class InstructorLevelController {

    private final LevelProgressionService levelProgressionService;
    private final CourseLevelRepository courseLevelRepository;
    private final LevelProgressRepository levelProgressRepository;
    private final ReattemptRequestRepository reattemptRequestRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final UserRepository userRepository;
    private final AuthorizationPolicyService authorizationPolicyService;
    private final AuditLogService auditLogService;

    // ─── Level Management ────────────────────────────────────────────

    @PostMapping("/courses/{courseId}")
    public ResponseEntity<CourseLevel> createLevel(
            @PathVariable Integer courseId,
            @RequestBody CourseLevel level,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        authorizationPolicyService.assertCourseOwner(courseId, userDetails.getUsername());

        CourseLevel created = levelProgressionService.createLevel(courseId, level);
        auditLogService.logEvent(userDetails.getUsername(), "INSTRUCTOR", "COURSE_LEVEL",
                String.valueOf(created.getLevelId()), "CREATED",
                Map.of("courseId", courseId, "levelNumber", created.getLevelNumber()), null, null, null,
                "Instructor created level " + created.getLevelNumber() + ": " + created.getTitle());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/courses/{courseId}")
    public ResponseEntity<List<CourseLevel>> getCourseLevels(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        authorizationPolicyService.assertCourseOwner(courseId, userDetails.getUsername());
        return ResponseEntity.ok(levelProgressionService.getLevelsForCourse(courseId));
    }

    @PutMapping("/{levelId}")
    public ResponseEntity<CourseLevel> updateLevel(
            @PathVariable Long levelId,
            @RequestBody CourseLevel updatedData,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        CourseLevel level = levelProgressionService.getLevelById(levelId);
        authorizationPolicyService.assertCourseOwner(level.getCourse().getCourseId(), userDetails.getUsername());
        return ResponseEntity.ok(levelProgressionService.updateLevel(levelId, updatedData));
    }

    @PutMapping("/{levelId}/status")
    public ResponseEntity<CourseLevel> updateLevelStatus(
            @PathVariable Long levelId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        CourseLevel level = levelProgressionService.getLevelById(levelId);
        authorizationPolicyService.assertCourseOwner(level.getCourse().getCourseId(), userDetails.getUsername());
        String statusStr = body.get("status");
        CourseLevel.LevelStatus status;
        try {
            status = CourseLevel.LevelStatus.valueOf(statusStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status: " + statusStr);
        }
        return ResponseEntity.ok(levelProgressionService.updateLevelStatus(levelId, status));
    }

    @DeleteMapping("/{levelId}")
    public ResponseEntity<?> deleteLevel(
            @PathVariable Long levelId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        CourseLevel level = levelProgressionService.getLevelById(levelId);
        authorizationPolicyService.assertCourseOwner(level.getCourse().getCourseId(), userDetails.getUsername());
        levelProgressionService.deleteLevel(levelId);
        return ResponseEntity.ok(Map.of("message", "Level deleted successfully"));
    }

    // ─── Student Progress ────────────────────────────────────────────

    @GetMapping("/courses/{courseId}/student-progress")
    public ResponseEntity<List<Map<String, Object>>> getStudentProgress(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        authorizationPolicyService.assertCourseOwner(courseId, userDetails.getUsername());

        List<CourseEnrollment> enrollments = courseEnrollmentRepository.findByCourse_CourseId(courseId);
        List<Map<String, Object>> result = new ArrayList<>();

        for (CourseEnrollment enrollment : enrollments) {
            Integer studentId = enrollment.getStudent().getUserId();
            List<LevelProgress> progressList = levelProgressionService.getStudentCourseProgress(studentId, courseId);

            long completedLevels = progressList.stream()
                    .filter(p -> p.getLevelStatus() == LevelProgress.LevelOverallStatus.COMPLETED)
                    .count();

            Map<String, Object> studentInfo = new LinkedHashMap<>();
            studentInfo.put("studentId", studentId);
            studentInfo.put("studentName", enrollment.getStudent().getFullName());
            studentInfo.put("studentEmail", enrollment.getStudent().getEmail());
            studentInfo.put("enrolledAt", enrollment.getEnrolledAt());
            studentInfo.put("completedLevels", completedLevels);
            studentInfo.put("totalLevels", progressList.size());
            studentInfo.put("progressPercent", progressList.size() > 0
                    ? (int) Math.round((double) completedLevels / progressList.size() * 100) : 0);

            // Current level info
            Optional<LevelProgress> current = progressList.stream()
                    .filter(p -> p.getLevelStatus() != LevelProgress.LevelOverallStatus.COMPLETED
                            && p.getLevelStatus() != LevelProgress.LevelOverallStatus.LOCKED)
                    .findFirst();
            current.ifPresent(cp -> {
                studentInfo.put("currentLevel", cp.getLevel().getLevelNumber());
                studentInfo.put("currentLevelTitle", cp.getLevel().getTitle());
                studentInfo.put("currentLevelStatus", cp.getLevelStatus().name());
            });

            // Per-level details
            List<Map<String, Object>> levels = new ArrayList<>();
            for (LevelProgress p : progressList) {
                Map<String, Object> levelDetail = new LinkedHashMap<>();
                levelDetail.put("levelId", p.getLevel().getLevelId());
                levelDetail.put("levelNumber", p.getLevel().getLevelNumber());
                levelDetail.put("title", p.getLevel().getTitle());
                levelDetail.put("levelStatus", p.getLevelStatus().name());
                levelDetail.put("learningStatus", p.getLearningStatus().name());
                levelDetail.put("quizStatus", p.getQuizStatus().name());
                levelDetail.put("assessmentStatus", p.getAssessmentStatus().name());
                levels.add(levelDetail);
            }
            studentInfo.put("levels", levels);
            result.add(studentInfo);
        }

        return ResponseEntity.ok(result);
    }

    // ─── Reattempt Requests ──────────────────────────────────────────

    @GetMapping("/courses/{courseId}/reattempt-requests")
    public ResponseEntity<List<ReattemptRequest>> getPendingReattemptRequests(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        authorizationPolicyService.assertCourseOwner(courseId, userDetails.getUsername());
        return ResponseEntity.ok(levelProgressionService.getPendingReattemptRequests(courseId));
    }

    @PostMapping("/reattempt-requests/{requestId}/review")
    public ResponseEntity<Map<String, Object>> reviewReattemptRequest(
            @PathVariable Long requestId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");

        User reviewer = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        boolean approved = Boolean.TRUE.equals(body.get("approved"));
        String comment = (String) body.get("comment");

        ReattemptRequest reviewed = levelProgressionService.reviewReattemptRequest(requestId, reviewer.getUserId(), approved, comment);

        auditLogService.logEvent(userDetails.getUsername(), reviewer.getRole().name(), "REATTEMPT_REQUEST",
                String.valueOf(requestId), approved ? "APPROVED" : "REJECTED",
                Map.of("studentId", reviewed.getStudent().getUserId(), "levelId", reviewed.getLevel().getLevelId()),
                null, null, null, "Instructor " + (approved ? "approved" : "rejected") + " reattempt request");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("requestId", reviewed.getRequestId());
        result.put("status", reviewed.getStatus().name());
        result.put("message", approved ? "Reattempt approved. Student can now book another attempt." : "Reattempt rejected.");
        return ResponseEntity.ok(result);
    }
}
