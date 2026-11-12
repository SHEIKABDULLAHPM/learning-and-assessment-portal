package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Centralized canonical student progression engine.
 *
 * <p>This is the SINGLE authoritative writer of a level's canonical progression
 * status (CLEARED / NOT_CLEARED / BLOCKED) AND the single writer of the immutable
 * {@link StudentLevelStatusHistory} audit trail. Assessment, proctoring, booking
 * and admin callers CONSUME these decisions — they must never mutate
 * {@code level_progress.progress_status} directly.</p>
 *
 * <p>Design rules enforced here:
 * <ul>
 *   <li>Assessment pass → {@code CLEARED} → next level unlocked.</li>
 *   <li>Assessment not completed → {@code NOT_CLEARED} → subsequent levels locked.</li>
 *   <li>Confirmed block (business/proctoring/admin) → {@code BLOCKED} → progression restricted.
 *       A raw proctoring violation NEVER auto-blocks; a confirmed decision is required.</li>
 *   <li>{@code LOCKED} is a DERIVED access state (computed from the preceding level),
 *       never persisted as a canonical status.</li>
 *   <li>Course completion is derived ONLY from level progression (all levels CLEARED)
 *       and reconciled onto {@code course_enrollments.completed}.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class StudentProgressionService {

    private static final Logger log = LoggerFactory.getLogger(StudentProgressionService.class);

    private final LevelProgressRepository levelProgressRepository;
    private final CourseLevelRepository courseLevelRepository;
    private final CourseEnrollmentRepository courseEnrollmentRepository;
    private final StudentLevelStatusHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;

    // ────────────────────────────────────────────────────────────────
    // Canonical status transitions (single writers)
    // ────────────────────────────────────────────────────────────────

    /**
     * Apply a canonical progression status to a (student, level) pair.
     *
     * <p>This is the ONLY method allowed to change {@code progressStatus}. It updates
     * the entity, appends an immutable audit row, broadcasts a real-time event, and
     * (on CLEARED) unlocks the next level + reconciles course completion.</p>
     *
     * @param studentId     the student
     * @param levelId       the level
     * @param newStatus     the canonical target status (CLEARED / NOT_CLEARED / BLOCKED)
     * @param source        the change source (ASSESSMENT / PROCTORING / ADMIN / SYSTEM)
     * @param changedById   admin/instructor who authorized the change, or null for system/assessment
     * @param reason        human-readable reason (persisted to the audit trail)
     * @return the updated progress entity
     */
    @Transactional
    public LevelProgress transitionStatus(Integer studentId, Long levelId,
                                          LevelProgress.ProgressStatus newStatus,
                                          StudentLevelStatusHistory.ChangeSource source,
                                          Integer changedById, String reason) {
        LevelProgress progress = loadOrThrow(studentId, levelId);
        LevelProgress.ProgressStatus previous = progress.getProgressStatus() == null
                ? LevelProgress.ProgressStatus.NOT_CLEARED
                : progress.getProgressStatus();

        if (previous == newStatus) {
            // A manual instructor verdict is still a decision worth auditing even when
            // the canonical status is unchanged (e.g. Not Cleared when the level was
            // already NOT_CLEARED from the Manual Correction finish). Append the history
            // row so the decision is recorded without mutating the status.
            if (source == StudentLevelStatusHistory.ChangeSource.INSTRUCTOR && reason != null) {
                appendHistory(studentId, levelId, previous, newStatus, source, changedById, reason);
                log.info("Level progression verdict recorded (no status change): student={}, level={}, {} ({})",
                        studentId, levelId, newStatus, reason);
            }
            log.debug("Level progress status unchanged for student {} level {}: {}",
                    studentId, levelId, newStatus);
            return progress;
        }

        progress.setProgressStatus(newStatus);
        progress.setUpdatedAt(LocalDateTime.now());
        if (newStatus == LevelProgress.ProgressStatus.CLEARED && progress.getCompletedAt() == null) {
            progress.setCompletedAt(LocalDateTime.now());
        }
        progress = levelProgressRepository.save(progress);

        appendHistory(studentId, levelId, previous, newStatus, source, changedById, reason);

        if (newStatus == LevelProgress.ProgressStatus.CLEARED) {
            unlockNextLevel(studentId, levelId);
            reconcileCourseCompletion(studentId, progress.getCourse().getCourseId());
        }

        publishStatusEvent(studentId, progress, previous, newStatus, source, reason);
        log.info("Level progression transition: student={}, level={}, {} -> {} ({})",
                studentId, levelId, previous, newStatus, source);
        return progress;
    }

    /**
     * Mark a level CLEARED (assessment passed). Unlocks the next level and
     * reconciles course completion.
     */
    @Transactional
    public LevelProgress markCleared(Integer studentId, Long levelId,
                                     StudentLevelStatusHistory.ChangeSource source,
                                     Integer changedById, String reason) {
        return transitionStatus(studentId, levelId, LevelProgress.ProgressStatus.CLEARED,
                source, changedById, reason);
    }

    /**
     * Mark a level NOT_CLEARED (assessment not completed). Subsequent levels remain locked.
     */
    @Transactional
    public LevelProgress markNotCleared(Integer studentId, Long levelId,
                                        StudentLevelStatusHistory.ChangeSource source,
                                        Integer changedById, String reason) {
        return transitionStatus(studentId, levelId, LevelProgress.ProgressStatus.NOT_CLEARED,
                source, changedById, reason);
    }

    /**
     * Mark a level BLOCKED. Requires a CONFIRMED decision — never called from a raw
     * proctoring violation event. Recommended callers: admin/instructor override
     * (source ADMIN) or a proctoring review that produced a confirmed block verdict
     * (source PROCTORING).
     */
    @Transactional
    public LevelProgress markBlocked(Integer studentId, Long levelId,
                                     StudentLevelStatusHistory.ChangeSource source,
                                     Integer changedById, String reason) {
        if (source == StudentLevelStatusHistory.ChangeSource.ASSESSMENT) {
            throw new IllegalArgumentException("ASSESSMENT source cannot produce a BLOCKED status");
        }
        return transitionStatus(studentId, levelId, LevelProgress.ProgressStatus.BLOCKED,
                source, changedById, reason);
    }

    // ────────────────────────────────────────────────────────────────
    // Derived access + course completion
    // ────────────────────────────────────────────────────────────────

    /**
     * Whether a level is currently accessible to the student (derived access state).
     *
     * <p>The progression chain is the ordered list of PUBLISHED levels — draft and
     * archived levels are not student content, so they can neither hold the first
     * slot nor block a later published level. Within that chain a level is reachable
     * only when the previous published level is CLEARED; the first published level is
     * always open. A BLOCKED level is never accessible regardless of its predecessors.</p>
     */
    @Transactional(readOnly = true)
    public boolean isLevelAccessible(Integer studentId, Long levelId) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElse(null);
        if (progress == null) return false;
        if (progress.getProgressStatus() == LevelProgress.ProgressStatus.BLOCKED) return false;

        CourseLevel level = progress.getLevel();
        if (level == null || level.getCourse() == null) return true;
        Integer courseId = level.getCourse().getCourseId();

        List<CourseLevel> published = courseLevelRepository
                .findByCourse_CourseIdOrderByLevelNumberAsc(courseId).stream()
                .filter(candidate -> candidate.getStatus() == CourseLevel.LevelStatus.PUBLISHED)
                .toList();

        int index = -1;
        for (int i = 0; i < published.size(); i++) {
            if (published.get(i).getLevelId().equals(level.getLevelId())) {
                index = i;
                break;
            }
        }

        if (index < 0) {
            // The level itself is not published (admin/instructor view): keep the legacy
            // numeric-predecessor rule so those surfaces still render a stable state.
            if (level.getLevelNumber() == null || level.getLevelNumber() <= 1) return true;
            Optional<CourseLevel> prev = courseLevelRepository
                    .findByCourse_CourseIdAndLevelNumber(courseId, level.getLevelNumber() - 1);
            if (prev.isEmpty()) return true;
            return levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(prev.get().getLevelId(), studentId)
                    .map(p -> p.getProgressStatus() == LevelProgress.ProgressStatus.CLEARED)
                    .orElse(false);
        }

        // First published level (or a course with no levels) → open.
        if (index == 0) return true;

        CourseLevel previousPublished = published.get(index - 1);
        return levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(previousPublished.getLevelId(), studentId)
                .map(p -> p.getProgressStatus() == LevelProgress.ProgressStatus.CLEARED)
                .orElse(false);
    }

    /**
     * Number of CLEARED levels for a student in a course.
     */
    @Transactional(readOnly = true)
    public long countClearedLevels(Integer studentId, Integer courseId) {
        return levelProgressRepository.findByStudent_UserIdAndCourse_CourseIdOrderByLevel_LevelNumberAsc(
                        studentId, courseId).stream()
                .filter(p -> p.getProgressStatus() == LevelProgress.ProgressStatus.CLEARED)
                .count();
    }

    /**
     * Whether the student has cleared ALL PUBLISHED levels of the course (course
     * completion is derived exclusively from level progression). Draft/archived
     * levels are not student content, so they neither block nor complete a course.
     */
    @Transactional(readOnly = true)
    public boolean isCourseCompleted(Integer studentId, Integer courseId) {
        List<CourseLevel> levels = courseLevelRepository.findByCourse_CourseIdOrderByLevelNumberAsc(courseId);
        if (levels.isEmpty()) return false;
        List<Long> publishedLevelIds = levels.stream()
                .filter(level -> level.getStatus() == CourseLevel.LevelStatus.PUBLISHED)
                .map(CourseLevel::getLevelId)
                .toList();
        if (publishedLevelIds.isEmpty()) return false;
        long cleared = levelProgressRepository
                .findByStudent_UserIdAndCourse_CourseIdOrderByLevel_LevelNumberAsc(studentId, courseId).stream()
                .filter(p -> p.getProgressStatus() == LevelProgress.ProgressStatus.CLEARED)
                .filter(p -> p.getLevel() != null
                        && publishedLevelIds.contains(p.getLevel().getLevelId()))
                .count();
        return cleared == publishedLevelIds.size();
    }

    /**
     * Reconcile {@code course_enrollments.completed} with the derived definition
     * (all levels CLEARED). Idempotent — no-op when already consistent.
     */
    @Transactional
    public void reconcileCourseCompletion(Integer studentId, Integer courseId) {
        courseEnrollmentRepository.findByCourse_CourseIdAndStudent_UserId(courseId, studentId).ifPresent(enrollment -> {
            boolean derived = isCourseCompleted(studentId, courseId);
            boolean stored = Boolean.TRUE.equals(enrollment.getCompleted());
            if (derived && !stored) {
                enrollment.setCompleted(true);
                enrollment.setCompletedAt(LocalDateTime.now());
                courseEnrollmentRepository.save(enrollment);
                log.info("Course {} reconciled COMPLETED for student {}", courseId, studentId);
            } else if (!derived && stored) {
                enrollment.setCompleted(false);
                enrollment.setCompletedAt(null);
                courseEnrollmentRepository.save(enrollment);
                log.info("Course {} reconciled NOT-completed for student {} (level progression regressed)", courseId, studentId);
            }
        });
    }

    // ────────────────────────────────────────────────────────────────
    // Read helpers for the Admin Student Management API
    // ────────────────────────────────────────────────────────────────

    /**
     * Canonical status plus derived LOCKED access state for a level, exposed to
     * admin/instructor/student views. LOCKED is computed, never stored.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> buildLevelStatusView(Integer studentId, LevelProgress progress) {
        Map<String, Object> view = new LinkedHashMap<>();
        boolean accessible = isLevelAccessible(studentId, progress.getLevel().getLevelId());
        view.put("levelId", progress.getLevel().getLevelId());
        view.put("levelNumber", progress.getLevel().getLevelNumber());
        view.put("title", progress.getLevel().getTitle());
        view.put("levelStatus", progress.getLevelStatus().name());
        view.put("progressStatus", progress.getProgressStatus().name());
        view.put("locked", !accessible); // LOCKED is derived, never canonical
        view.put("completedAt", progress.getCompletedAt());
        view.put("updatedAt", progress.getUpdatedAt());
        return view;
    }

    // ────────────────────────────────────────────────────────────────
    // History / audit access
    // ────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<StudentLevelStatusHistory> getHistoryForStudent(Integer studentId) {
        return historyRepository.findByStudent_UserIdOrderByCreatedAtDesc(studentId);
    }

    @Transactional(readOnly = true)
    public List<StudentLevelStatusHistory> getHistoryForStudentCourse(Integer studentId, Integer courseId) {
        return historyRepository.findByStudent_UserIdAndCourse_CourseIdOrderByCreatedAtDesc(studentId, courseId);
    }

    // ────────────────────────────────────────────────────────────────
    // Private helpers
    // ────────────────────────────────────────────────────────────────

    private LevelProgress loadOrThrow(Integer studentId, Long levelId) {
        return levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Level progress not found for student " + studentId + " level " + levelId));
    }

    private void appendHistory(Integer studentId, Long levelId,
                               LevelProgress.ProgressStatus previous,
                               LevelProgress.ProgressStatus newStatus,
                               StudentLevelStatusHistory.ChangeSource source,
                               Integer changedById, String reason) {
        LevelProgress progress = levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(levelId, studentId).orElse(null);
        if (progress == null) return;
        User changedBy = changedById == null ? null : userRepository.findById(changedById).orElse(null);
        StudentLevelStatusHistory history = StudentLevelStatusHistory.builder()
                .student(progress.getStudent())
                .course(progress.getCourse())
                .level(progress.getLevel())
                .previousStatus(previous)
                .newStatus(newStatus)
                .changeSource(source)
                .changedBy(changedBy)
                .reason(reason)
                .build();
        historyRepository.save(history);
    }

    /**
     * Unlock the next level (derive its access state) when a level is CLEARED.
     * The next level's canonical status is unchanged — only its derived lock is lifted.
     * Draft/archived levels are invisible to students, so the chain skips them.
     */
    private void unlockNextLevel(Integer studentId, Long clearedLevelId) {
        CourseLevel clearedLevel = courseLevelRepository.findById(clearedLevelId).orElse(null);
        if (clearedLevel == null || clearedLevel.getCourse() == null) return;
        Optional<CourseLevel> next = courseLevelRepository
                .findByCourse_CourseIdOrderByLevelNumberAsc(clearedLevel.getCourse().getCourseId()).stream()
                .filter(candidate -> candidate.getLevelNumber() != null
                        && candidate.getLevelNumber() > clearedLevel.getLevelNumber()
                        && candidate.getStatus() == CourseLevel.LevelStatus.PUBLISHED)
                .findFirst();
        if (next.isEmpty()) return;
        levelProgressRepository.findByLevel_LevelIdAndStudent_UserId(next.get().getLevelId(), studentId)
                .ifPresent(nextProgress -> {
                    // Derive the legacy levelStatus so existing workflows (bookSlot,
                    // getLevelDashboard) observe the unlocked state without a schema change.
                    if (nextProgress.getLevelStatus() == LevelProgress.LevelOverallStatus.LOCKED) {
                        nextProgress.setLevelStatus(LevelProgress.LevelOverallStatus.AVAILABLE);
                        nextProgress.setUpdatedAt(LocalDateTime.now());
                        levelProgressRepository.save(nextProgress);
                        log.info("Derived-unlocked level {} for student {} (previous level cleared)",
                                next.get().getLevelId(), studentId);
                    }
                });
    }

    private void publishStatusEvent(Integer studentId, LevelProgress progress,
                                    LevelProgress.ProgressStatus previous,
                                    LevelProgress.ProgressStatus newStatus,
                                    StudentLevelStatusHistory.ChangeSource source, String reason) {
        try {
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("event", "PROGRESSION_STATUS_CHANGED");
            event.put("studentId", studentId);
            event.put("courseId", progress.getCourse().getCourseId());
            event.put("levelId", progress.getLevel().getLevelId());
            event.put("previousStatus", previous.name());
            event.put("newStatus", newStatus.name());
            event.put("source", source.name());
            event.put("reason", reason);
            event.put("timestamp", LocalDateTime.now().toString());
            messagingTemplate.convertAndSend("/topic/progression/student/" + studentId, event);
        } catch (Exception ex) {
            log.warn("Failed to broadcast progression event for student {}: {}", studentId, ex.toString());
        }
    }
}