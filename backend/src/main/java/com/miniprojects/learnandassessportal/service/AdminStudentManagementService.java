package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Admin-facing Student Management &amp; Course-Level Progression API service.
 *
 * <p>This service OWNS the admin drill-down (students → courses → levels → status)
 * and the manual status-override path. All progression STATE CHANGES are delegated
 * to {@link StudentProgressionService} — this class never writes
 * {@code progress_status} directly. Controllers remain thin request handlers.</p>
 */
@Service
@RequiredArgsConstructor
public class AdminStudentManagementService {

    private final UserRepository userRepository;
    private final CourseRepository courseRepository;
    private final CourseLevelRepository courseLevelRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final LevelProgressRepository levelProgressRepository;
    private final StudentProgressionService progressionService;

    // ────────────────────────────────────────────────────────────────
    // Student list (server-side pagination + filters)
    // ────────────────────────────────────────────────────────────────

    /**
     * Paginated student list with server-side search + filters.
     * Search = name/email; filters = courseId, levelId, status (canonical).
     * Never pulls the whole student population into memory.
     */
    @Transactional(readOnly = true)
    public Page<Map<String, Object>> listStudents(Integer page, Integer size,
                                                  String search,
                                                  Integer courseId, Long levelId,
                                                  String status) {
        if (page == null || page < 0) page = 0;
        if (size == null || size <= 0 || size > 100) size = 25;
        Pageable pageable = PageRequest.of(page, size);

        LevelProgress.ProgressStatus statusEnum = parseStatus(status);

        Page<User> users = userRepository.findStudentsFiltered(
                blankToNull(search), courseId, levelId, statusEnum, pageable);

        return users.map(this::toStudentSummary);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getStudentDetail(Integer studentId) {
        User student = getStudentOrThrow(studentId);
        Map<String, Object> detail = toStudentSummary(student);
        detail.put("enrollments", loadEnrollmentSummaries(studentId));
        detail.put("progressHistory", progressionService.getHistoryForStudent(studentId)
                .stream().map(this::toHistoryView).toList());
        return detail;
    }

    // ────────────────────────────────────────────────────────────────
    // Student → Courses drill-down
    // ────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getStudentCourses(Integer studentId) {
        getStudentOrThrow(studentId);
        List<CourseEnrollment> enrollments = courseEnrollmentRepository.findByStudent_UserId(studentId);
        List<Map<String, Object>> result = new ArrayList<>();
        for (CourseEnrollment enrollment : enrollments) {
            Course course = enrollment.getCourse();
            if (course == null) continue;
            List<CourseLevel> levels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(course.getCourseId());
            long cleared = progressionService.countClearedLevels(studentId, course.getCourseId());
            long blocked = countBlockedLevels(studentId, course.getCourseId());
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("courseId", course.getCourseId());
            entry.put("courseTitle", course.getTitle());
            entry.put("enrolledAt", enrollment.getEnrolledAt());
            entry.put("completed", Boolean.TRUE.equals(enrollment.getCompleted()));
            entry.put("completedAt", enrollment.getCompletedAt());
            entry.put("totalLevels", levels.size());
            entry.put("clearedLevels", cleared);
            entry.put("blockedLevels", blocked);
            entry.put("progressPercent", levels.isEmpty() ? 0 : (int) Math.round(cleared * 100.0 / levels.size()));
            result.add(entry);
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getStudentCourse(Integer studentId, Integer courseId) {
        getStudentOrThrow(studentId);
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        return getStudentCourses(studentId).stream()
                .filter(e -> Integer.valueOf(courseId).equals(e.get("courseId")))
                .findFirst()
                .orElseGet(() -> Map.of(
                        "courseId", courseId,
                        "courseTitle", course.getTitle(),
                        "enrolled", false,
                        "totalLevels", courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId).size(),
                        "clearedLevels", 0L,
                        "progressPercent", 0));
    }

    // ────────────────────────────────────────────────────────────────
    // Student → Course → Levels drill-down
    // ────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Map<String, Object> getStudentCourseLevels(Integer studentId, Integer courseId) {
        getStudentOrThrow(studentId);
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found")); // The student may not be enrolled; levels still viewable to admin

        List<CourseLevel> levels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId);
        List<Map<String, Object>> result = new ArrayList<>();
        for (CourseLevel level : levels) {
            LevelProgress progress = levelProgressRepository
                    .findByLevel_LevelIdAndStudent_UserId(level.getLevelId(), studentId).orElse(null);
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("levelId", level.getLevelId());
            view.put("levelNumber", level.getLevelNumber());
            view.put("title", level.getTitle());
            view.put("status", level.getStatus().name());
            if (progress == null) {
                // No progress row (e.g. admin-enrolled before initializeCourseProgress ran).
                view.put("progressStatus", LevelProgress.ProgressStatus.NOT_CLEARED.name());
                view.put("learningStatus", LevelProgress.LearningStatus.NOT_STARTED.name());
                view.put("quizStatus", LevelProgress.QuizStatus.LOCKED.name());
                view.put("assessmentStatus", LevelProgress.AssessmentStatus.LOCKED.name());
                view.put("levelStatus", LevelProgress.LevelOverallStatus.LOCKED.name());
                view.put("locked", level.getLevelNumber() != null && level.getLevelNumber() > 1);
                view.put("completedAt", null);
                view.put("totalAttemptCount", 0);
                view.put("currentCycleAttemptCount", 0);
                view.put("attemptCount", 0);
            } else {
                view.put("progressStatus", progress.getProgressStatus().name());
                view.put("learningStatus", progress.getLearningStatus().name());
                view.put("quizStatus", progress.getQuizStatus().name());
                view.put("assessmentStatus", progress.getAssessmentStatus().name());
                view.put("levelStatus", progress.getLevelStatus().name());
                view.put("locked", !progressionService.isLevelAccessible(studentId, level.getLevelId()));
                view.put("completedAt", progress.getCompletedAt());
                view.put("updatedAt", progress.getUpdatedAt());
                view.put("totalAttemptCount", progress.getTotalAttemptCount() != null ? progress.getTotalAttemptCount() : 0);
                view.put("currentCycleAttemptCount", progress.getCurrentCycleAttemptCount() != null ? progress.getCurrentCycleAttemptCount() : 0);
                view.put("attemptCount", progress.getTotalAttemptCount() != null ? progress.getTotalAttemptCount() : 0);
            }
            result.add(view);
        }

        Map<String, Object> wrapper = new LinkedHashMap<>();
        wrapper.put("studentId", studentId);
        wrapper.put("courseId", courseId);
        wrapper.put("courseTitle", course.getTitle());
        wrapper.put("levels", result);
        wrapper.put("history", progressionService.getHistoryForStudentCourse(studentId, courseId)
                .stream().map(this::toHistoryView).toList());
        return wrapper;
    }

    // ────────────────────────────────────────────────────────────────
    // Manual status override (ADMIN source)
    // ────────────────────────────────────────────────────────────────

    /**
     * Admin manually sets a level's canonical status. Delegates ALL state change +
     * audit + unlock + course-completion reconciliation to {@link StudentProgressionService}.
     * Returns the resulting progression for the affected (course, level) list.
     */
    @Transactional
    public Map<String, Object> setLevelStatus(Integer adminId, Integer studentId, Integer courseId,
                                              Long levelId, String status, String reason) {
        getStudentOrThrow(studentId);
        CourseLevel level = courseLevelRepository.findById(levelId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level not found"));
        if (level.getCourse() == null || !level.getCourse().getCourseId().equals(courseId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Level does not belong to the given course");
        }
        LevelProgress.ProgressStatus target = parseStatusOrThrow(status);

        // Ensure a progress row exists so the transition is meaningful even for
        // students admin-enrolled before initializeCourseProgress was wired in.
        levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElseGet(() -> ensureProgressRow(studentId, courseId, level, target));

        progressionService.transitionStatus(studentId, levelId, target,
                StudentLevelStatusHistory.ChangeSource.ADMIN, adminId, reason);

        // Reconcile course completion AFTER any transition (cleared → may complete;
        // regressed → may un-complete).
        progressionService.reconcileCourseCompletion(studentId, courseId);

        Map<String, Object> levelsView = getStudentCourseLevels(studentId, courseId);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("studentId", studentId);
        response.put("courseId", courseId);
        response.put("levelId", levelId);
        response.put("status", target.name());
        response.put("reason", reason);
        response.put("levels", levelsView.get("levels"));
        response.put("history", levelsView.get("history"));
        return response;
    }

    // ────────────────────────────────────────────────────────────────
    // Private helpers
    // ────────────────────────────────────────────────────────────────

    private User getStudentOrThrow(Integer studentId) {
        User user = userRepository.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        if (user.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User is not a STUDENT");
        }
        return user;
    }

    private long countBlockedLevels(Integer studentId, Integer courseId) {
        return levelProgressRepository.findByStudent_UserIdAndCourse_CourseIdOrderByLevel_LevelNumberAsc(
                        studentId, courseId).stream()
                .filter(p -> p.getProgressStatus() == LevelProgress.ProgressStatus.BLOCKED)
                .count();
    }

    private LevelProgress ensureProgressRow(Integer studentId, Integer courseId, CourseLevel level,
                                            LevelProgress.ProgressStatus initial) {
        User student = userRepository.findById(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        LevelProgress progress = LevelProgress.builder()
                .level(level)
                .student(student)
                .course(course)
                .progressStatus(initial)
                .learningStatus(LevelProgress.LearningStatus.NOT_STARTED)
                .quizStatus(LevelProgress.QuizStatus.LOCKED)
                .assessmentStatus(LevelProgress.AssessmentStatus.LOCKED)
                .levelStatus(initial == LevelProgress.ProgressStatus.CLEARED
                        ? LevelProgress.LevelOverallStatus.COMPLETED
                        : LevelProgress.LevelOverallStatus.IN_PROGRESS)
                .overallStatus(LevelProgress.OverallStatus.NOT_STARTED)
                .build();
        return levelProgressRepository.save(progress);
    }

    private List<Map<String, Object>> loadEnrollmentSummaries(Integer studentId) {
        List<Map<String, Object>> enrollments = new ArrayList<>();
        for (CourseEnrollment enrollment : courseEnrollmentRepository.findByStudent_UserId(studentId)) {
            Course course = enrollment.getCourse();
            if (course == null) continue;
            long cleared = progressionService.countClearedLevels(studentId, course.getCourseId());
            int total = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(course.getCourseId()).size();
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("courseId", course.getCourseId());
            entry.put("courseTitle", course.getTitle());
            entry.put("completed", Boolean.TRUE.equals(enrollment.getCompleted()));
            entry.put("completedAt", enrollment.getCompletedAt());
            entry.put("totalLevels", total);
            entry.put("clearedLevels", cleared);
            entry.put("progressPercent", total == 0 ? 0 : (int) Math.round(cleared * 100.0 / total));
            enrollments.add(entry);
        }
        return enrollments;
    }

    private Map<String, Object> toStudentSummary(User student) {
        List<CourseEnrollment> enrollments = courseEnrollmentRepository.findByStudent_UserId(student.getUserId());
        long completedCourses = enrollments.stream()
                .filter(e -> Boolean.TRUE.equals(e.getCompleted()))
                .count();
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("userId", student.getUserId());
        summary.put("fullName", student.getFullName());
        summary.put("email", student.getEmail());
        summary.put("rollNumber", student.getRollNumber());
        summary.put("program", student.getProgram());
        summary.put("year", student.getYear());
        summary.put("semester", student.getSemester());
        summary.put("department", student.getDepartment());
        summary.put("active", student.getAccountStatus() == User.AccountStatus.ACTIVE);
        summary.put("enrolledCourseCount", enrollments.size());
        summary.put("completedCourseCount", completedCourses);
        return summary;
    }

    private Map<String, Object> toHistoryView(StudentLevelStatusHistory h) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("historyId", h.getHistoryId());
        view.put("courseId", h.getCourse().getCourseId());
        view.put("courseTitle", h.getCourse().getTitle());
        view.put("levelId", h.getLevel().getLevelId());
        view.put("levelNumber", h.getLevel().getLevelNumber());
        view.put("previousStatus", h.getPreviousStatus() == null ? null : h.getPreviousStatus().name());
        view.put("newStatus", h.getNewStatus().name());
        view.put("changeSource", h.getChangeSource().name());
        view.put("changedBy",
                h.getChangedBy() == null ? null : h.getChangedBy().getFullName());
        view.put("reason", h.getReason());
        view.put("createdAt", h.getCreatedAt());
        return view;
    }

    private LevelProgress.ProgressStatus parseStatus(String status) {
        if (status == null || status.isBlank()) return null;
        try {
            return LevelProgress.ProgressStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid status '" + status + "'. Allowed: CLEARED, NOT_CLEARED, BLOCKED");
        }
    }

    private LevelProgress.ProgressStatus parseStatusOrThrow(String status) {
        LevelProgress.ProgressStatus parsed = parseStatus(status);
        if (parsed == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "status is required");
        }
        return parsed;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}