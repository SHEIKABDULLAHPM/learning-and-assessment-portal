package com.miniprojects.learnandassessportal.repository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Cleanup for the tables that still carry NO ACTION foreign keys into the assessment,
 * course and user subtrees but have no JPA entity any more.
 *
 * <p><b>Why this exists.</b> Three legacy tables were created/maintained by the runtime
 * schema guard and are no longer written by application code, but their constraints are
 * still enforced by the database:</p>
 * <ul>
 *   <li>{@code code_reviews} — NO ACTION onto {@code assessments}, {@code courses},
 *       {@code users} <em>and</em> {@code assessment_results}. A single code-review
 *       request therefore blocked deleting the assessment (FK 1451), deleting the course,
 *       deleting the student, <em>and</em> deleting the result it points at.</li>
 *   <li>{@code code_review_messages} — NO ACTION onto {@code code_reviews} and
 *       {@code users}, so messages must go before the review they belong to.</li>
 *   <li>{@code assessment_slots} — the pre-booking per-student slot table, NO ACTION onto
 *       {@code assessments} and {@code users}.</li>
 * </ul>
 *
 * <p>Each delete is table-existence guarded: a database where the guard never created the
 * table (or where it has since been dropped) is a normal state, not an error.</p>
 */
@Repository
@RequiredArgsConstructor
@Slf4j
public class LegacyTableCleanupRepository {

    private static final String CODE_REVIEWS = "code_reviews";
    private static final String CODE_REVIEW_MESSAGES = "code_review_messages";
    private static final String ASSESSMENT_SLOTS = "assessment_slots";

    private final JdbcTemplate jdbcTemplate;

    /**
     * Removes the legacy rows that point at one assessment.
     *
     * <p>Messages go first because they reference a review with NO ACTION, and the reviews
     * go before the results/attempts they reference.</p>
     *
     * @return how many rows were removed (for the caller's audit log)
     */
    public int deleteForAssessment(Long assessmentId) {
        int removed = 0;
        if (tableExists(CODE_REVIEWS)) {
            if (tableExists(CODE_REVIEW_MESSAGES)) {
                removed += update("DELETE m FROM " + CODE_REVIEW_MESSAGES + " m "
                        + "JOIN " + CODE_REVIEWS + " r ON m.review_id = r.id "
                        + "WHERE r.assessment_id = ?", assessmentId);
            }
            removed += update("DELETE FROM " + CODE_REVIEWS + " WHERE assessment_id = ?", assessmentId);
        }
        if (tableExists(ASSESSMENT_SLOTS)) {
            removed += update("DELETE FROM " + ASSESSMENT_SLOTS + " WHERE assessment_id = ?", assessmentId);
        }
        return removed;
    }

    /** Removes the legacy rows scoped to a whole course (used by the course delete cascade). */
    public int deleteForCourse(Integer courseId) {
        int removed = 0;
        if (tableExists(CODE_REVIEWS)) {
            if (tableExists(CODE_REVIEW_MESSAGES)) {
                removed += update("DELETE m FROM " + CODE_REVIEW_MESSAGES + " m "
                        + "JOIN " + CODE_REVIEWS + " r ON m.review_id = r.id "
                        + "WHERE r.course_id = ?", courseId);
            }
            removed += update("DELETE FROM " + CODE_REVIEWS + " WHERE course_id = ?", courseId);
        }
        if (tableExists(ASSESSMENT_SLOTS)) {
            removed += update("DELETE FROM " + ASSESSMENT_SLOTS + " s "
                    + "JOIN assessments a ON s.assessment_id = a.assessment_id "
                    + "WHERE a.course_id = ?", courseId);
        }
        return removed;
    }

    /**
     * Removes the legacy rows that reference a user on either side (student or reviewing
     * instructor), so account deletion is not blocked by a code-review request.
     */
    public int deleteForUser(Integer userId) {
        int removed = 0;
        if (tableExists(CODE_REVIEWS)) {
            if (tableExists(CODE_REVIEW_MESSAGES)) {
                removed += update("DELETE m FROM " + CODE_REVIEW_MESSAGES + " m "
                        + "JOIN " + CODE_REVIEWS + " r ON m.review_id = r.id "
                        + "WHERE r.student_id = ? OR r.instructor_id = ?", userId, userId);
            }
            removed += update("DELETE FROM " + CODE_REVIEWS
                    + " WHERE student_id = ? OR instructor_id = ?", userId, userId);
        }
        if (tableExists(ASSESSMENT_SLOTS)) {
            removed += update("DELETE FROM " + ASSESSMENT_SLOTS + " WHERE student_id = ?", userId);
        }
        return removed;
    }

    /** Table existence in the CURRENT schema; any lookup failure means "no such table". */
    private boolean tableExists(String table) {
        try {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.tables "
                            + "WHERE table_schema = DATABASE() AND table_name = ?",
                    Integer.class, table);
            return count != null && count > 0;
        } catch (Exception ex) {
            log.debug("Could not check for legacy table {}: {}", table, ex.getMessage());
            return false;
        }
    }

    private int update(String sql, Object... args) {
        try {
            return jdbcTemplate.update(sql, args);
        } catch (Exception ex) {
            // A legacy table can disappear between the check and the delete (or be locked);
            // this is a cleanup path and must never fail the caller's real delete.
            log.warn("Legacy cleanup skipped for [{}]: {}", sql, ex.getMessage());
            return 0;
        }
    }
}
