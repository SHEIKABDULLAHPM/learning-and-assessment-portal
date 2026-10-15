package com.miniprojects.learnandassessportal.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

@Configuration
public class SchemaMigrationConfig {

    private static final Logger log = LoggerFactory.getLogger(SchemaMigrationConfig.class);

    @Bean
    CommandLineRunner ensureSlotSchedulingSchema(JdbcTemplate jdbcTemplate) {
        return args -> {
            try {
                // Proctoring tables are now managed by JPA entities – do NOT drop them.

                ensureColumn(jdbcTemplate, "assessments", "slot_start_date", "DATE NULL");
                ensureColumn(jdbcTemplate, "assessments", "slot_end_date", "DATE NULL");
                ensureColumn(jdbcTemplate, "assessments", "slot_start_hour", "INT NULL");

                ensureColumn(jdbcTemplate, "assessments", "negative_marking", "DOUBLE NOT NULL DEFAULT 0");
                try {
                    jdbcTemplate.execute("ALTER TABLE assessments MODIFY COLUMN negative_marking DOUBLE NOT NULL DEFAULT 0");
                } catch (Exception ex) {
                    log.warn("Could not widen assessments.negative_marking to DOUBLE: {}", ex.getMessage());
                }
                ensureColumn(jdbcTemplate, "assessments", "question_count", "INT NULL");
                ensureColumn(jdbcTemplate, "assessments", "marks_per_question", "INT NULL");
                ensureColumn(jdbcTemplate, "assessments", "partial_credit", "INT NULL");
                // pass_marks is a PERCENTAGE. Its column default was 100, which made the
                // absolute passing marks equal the total marks (a perfect score) for any
                // assessment inserted without an explicit criterion. Align it with
                // Assessment.DEFAULT_PASS_PERCENTAGE; existing rows are left untouched so
                // instructor-configured values survive. See V068.
                this.ensureColumnDefault(jdbcTemplate, "assessments", "pass_marks", "50");

                // Code review criteria configuration (assessment-specific)
                ensureColumn(jdbcTemplate, "assessments", "code_review_criteria_enabled", "BOOLEAN NOT NULL DEFAULT FALSE");
                ensureColumn(jdbcTemplate, "assessments", "code_review_min_percentage", "DOUBLE NULL");
                ensureColumn(jdbcTemplate, "assessments", "code_review_max_percentage", "DOUBLE NULL");
                ensureColumn(jdbcTemplate, "assessments", "code_review_require_all_tests", "BOOLEAN NOT NULL DEFAULT TRUE");
                ensureColumn(jdbcTemplate, "assessments", "code_review_require_clean_code", "BOOLEAN NOT NULL DEFAULT FALSE");
                ensureColumn(jdbcTemplate, "assessments", "code_review_criteria_rules", "TEXT NULL");

                // Code reviews enhancements for instructor solution, comments, and formatted slot/course
                ensureColumn(jdbcTemplate, "code_reviews", "instructor_comments", "LONGTEXT NULL");
                ensureColumn(jdbcTemplate, "code_reviews", "instructor_solution", "LONGTEXT NULL");
                ensureColumn(jdbcTemplate, "code_reviews", "slot_timing", "VARCHAR(100) NULL");
                ensureColumn(jdbcTemplate, "code_reviews", "course_name_with_level", "VARCHAR(255) NULL");
                ensureColumn(jdbcTemplate, "code_reviews", "question_id", "BIGINT NULL");
                ensureColumn(jdbcTemplate, "code_reviews", "question_number", "INT NULL");
                ensureColumn(jdbcTemplate, "code_reviews", "question_title", "VARCHAR(255) NULL");

                // Quiz enhancements: publish status, marks, and passing percentage
                ensureColumn(jdbcTemplate, "quizzes", "published", "BOOLEAN NOT NULL DEFAULT TRUE");
                ensureColumn(jdbcTemplate, "quizzes", "marks_per_question", "INT NOT NULL DEFAULT 1");
                ensureColumn(jdbcTemplate, "quizzes", "passing_percentage", "DOUBLE NOT NULL DEFAULT 50.0");
                ensureColumn(jdbcTemplate, "questions", "marks", "INT NOT NULL DEFAULT 1");

                // Deleting assessment questions must preserve submitted answers:
                // submissions are DETACHED (question_id -> NULL) and the question's
                // display data is snapshotted into question_snapshot so historical
                // results/reports keep rendering after the questions are removed.
                ensureColumn(jdbcTemplate, "assessment_questions", "question_type", "VARCHAR(30) NULL");

                ensureColumn(jdbcTemplate, "assessment_submissions", "question_snapshot", "LONGTEXT NULL");
                ensureColumnNullable(jdbcTemplate, "assessment_submissions", "question_id", "BIGINT");

                ensureColumn(jdbcTemplate, "assessment_slots", "slot_date", "DATE NULL");
                ensureColumn(jdbcTemplate, "assessment_slots", "slot_time", "TIME NULL");
                ensureColumn(jdbcTemplate, "assessment_slots", "slot_index", "INT NULL");

                // Slot status is persisted as a STRING enum. Widen any legacy MySQL
                // ENUM column so the newer EXPIRED value can always be stored.
                try {
                    jdbcTemplate.execute("ALTER TABLE assessment_slots MODIFY COLUMN status VARCHAR(255) NOT NULL DEFAULT 'BOOKED'");
                } catch (Exception ex) {
                    log.warn("Could not widen assessment_slots.status: {}", ex.getMessage());
                }
                ensureColumn(jdbcTemplate, "assessment_results", "attempt_number", "INT NULL");

                dropLegacyUniqueIndexOnAssessmentSlots(jdbcTemplate);

                ensureColumn(jdbcTemplate, "refresh_tokens", "issued_at", "DATETIME NULL");
                ensureColumn(jdbcTemplate, "refresh_tokens", "created_at", "DATETIME NULL");
                ensureColumn(jdbcTemplate, "refresh_tokens", "revoked", "TINYINT(1) NOT NULL DEFAULT 0");

                // Backfill any NULL auth_id before applying NOT NULL. The table is
                // `users` (lowercase) on case-sensitive MySQL (Linux, lower_case_table_names=0)
                // while the entity maps `Users` — metadata lookups are case-insensitive,
                // raw SQL is not, so lowercase works on every host.
                try {
                    jdbcTemplate.execute(
                        "UPDATE users SET auth_id = CONCAT(role, user_id) WHERE auth_id IS NULL");
                } catch (Exception ex) {
                    log.warn("Could not backfill users.auth_id: {}", ex.getMessage());
                }
                ensureColumnNotNull(jdbcTemplate, "users", "auth_id");

                // Per-user single-session epoch persisted for cross-instance
                // single-session enforcement (ActiveSessionRegistry). NULL means
                // "no session minted yet" — enforcement is suspended for that user.
                ensureColumn(jdbcTemplate, "users", "session_epoch", "BIGINT NULL");

                // FACULTY role has been removed; normalize legacy records.
                try {
                    jdbcTemplate.execute("UPDATE users SET role = 'INSTRUCTOR' WHERE role = 'FACULTY'");
                } catch (Exception ex) {
                    log.warn("Could not normalize FACULTY roles: {}", ex.getMessage());
                }

                // Backfill defaults for existing data when possible
                jdbcTemplate.execute("UPDATE assessments SET slot_start_date = DATE(scheduled_at) WHERE slot_start_date IS NULL");
                jdbcTemplate.execute("UPDATE assessments SET slot_end_date = DATE(scheduled_at) WHERE slot_end_date IS NULL");
                jdbcTemplate.execute("UPDATE assessments SET slot_start_hour = HOUR(scheduled_at) WHERE slot_start_hour IS NULL");
                jdbcTemplate.execute("UPDATE assessments SET slot_start_hour = 9 WHERE slot_start_hour IS NULL");

                jdbcTemplate.execute("UPDATE assessment_slots s JOIN assessments a ON s.assessment_id = a.assessment_id " +
                        "SET s.slot_date = DATE(a.scheduled_at) WHERE s.slot_date IS NULL");
                jdbcTemplate.execute("UPDATE assessment_slots s JOIN assessments a ON s.assessment_id = a.assessment_id " +
                        "SET s.slot_time = TIME(a.scheduled_at) WHERE s.slot_time IS NULL");
                jdbcTemplate.execute("UPDATE assessment_slots SET slot_index = 1 WHERE slot_index IS NULL");
                jdbcTemplate.execute("UPDATE assessment_results r " +
                        "JOIN (SELECT r2.result_id, COUNT(*) AS rn FROM assessment_results r2 " +
                        "  JOIN assessment_results r3 ON r3.assessment_id = r2.assessment_id " +
                        "    AND r3.student_id = r2.student_id AND r3.result_id <= r2.result_id " +
                        "  WHERE r2.attempt_number IS NULL GROUP BY r2.result_id) tmp " +
                        "ON r.result_id = tmp.result_id " +
                        "SET r.attempt_number = tmp.rn");
                jdbcTemplate.execute("UPDATE assessment_results SET attempt_number = 1 WHERE attempt_number IS NULL");
                // Cross-instance safety nets: without these unique constraints, two
                // instances finishing the same attempt (or saving the same question
                // answer) could both insert — producing duplicate result rows. The
                // code paths handle DataIntegrityViolationException gracefully, so
                // the constraint turns a silent duplicate into a clean idempotent path.
                ensureUniqueIndex(jdbcTemplate, "assessment_results",
                        "uq_assessment_results_attempt", "assessment_id, student_id, attempt_number");
                // NOTE: the legacy uq_assessment_submissions_question unique index is
                // intentionally NOT recreated here anymore — V035 replaces it with
                // uq_assessment_submissions_attempt_question (attempt-scoped) further
                // below. Leaving this recreate in place would churn the index on every
                // startup and would fail once a reattempt stores a second submission
                // for the same (assessment, question, student).
                jdbcTemplate.execute("UPDATE refresh_tokens SET issued_at = NOW() WHERE issued_at IS NULL");
                jdbcTemplate.execute("UPDATE refresh_tokens SET created_at = issued_at WHERE created_at IS NULL");
                jdbcTemplate.execute("UPDATE refresh_tokens SET revoked = 0 WHERE revoked IS NULL");
                // Notification prefs
                ensureColumn(jdbcTemplate, "Users", "email_notifications", "TINYINT(1) NOT NULL DEFAULT 1");
                ensureColumn(jdbcTemplate, "Users", "assessment_reminders", "TINYINT(1) NOT NULL DEFAULT 1");
                ensureColumn(jdbcTemplate, "Users", "course_updates", "TINYINT(1) NOT NULL DEFAULT 0");
                // Fix defaults for any existing rows without proper values
                jdbcTemplate.execute("UPDATE users SET email_notifications = 1 WHERE email_notifications IS NULL OR email_notifications = 0");
                jdbcTemplate.execute("UPDATE users SET assessment_reminders = 1 WHERE assessment_reminders IS NULL OR assessment_reminders = 0");
                jdbcTemplate.execute("UPDATE users SET course_updates = 0 WHERE course_updates IS NULL OR course_updates = 1");
                // Bookmarked count on results (result breakdown display)
                ensureColumn(jdbcTemplate, "assessment_results", "bookmarked_count", "INT NULL DEFAULT 0");
                // System settings table
                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS system_settings (" +
                    "id INT NOT NULL AUTO_INCREMENT, " +
                    "enable_self_registration TINYINT(1) NOT NULL DEFAULT 1, " +
                    "enable_google_auth TINYINT(1) NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY (id)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");

                // Server-persisted lesson progress (V029). The course player used to
                // keep completion state in localStorage only; this table is the source
                // of truth so progress follows the student across devices.
                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS lesson_progress (" +
                    "id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "user_id INT NOT NULL, " +
                    "lesson_id BIGINT NOT NULL, " +
                    "completed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "PRIMARY KEY (id), " +
                    "UNIQUE KEY uq_lesson_progress_user_lesson (user_id, lesson_id), " +
                    "KEY idx_lesson_progress_user (user_id), " +
                    "KEY idx_lesson_progress_lesson (lesson_id), " +
                    "CONSTRAINT fk_lesson_progress_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_lesson_progress_lesson FOREIGN KEY (lesson_id) REFERENCES lessons (lesson_id) ON DELETE CASCADE " +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");

                // AI proctoring capacity lease (V034). One row per student who holds a
                // slot in the AI engine's MAX_SESSIONS budget. The DB row is the
                // authoritative admission record — the engine's in-memory session store
                // is treated as a soft/evictable cache beneath it. Acquired at exam
                // start (registerFace), released on every terminal path, reconciled by a
                // periodic sweep so abandoned/expired leases can never leak capacity.
                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS ai_capacity_leases (" +
                    "id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "student_id INT NOT NULL, " +
                    "session_id VARCHAR(64) NOT NULL, " +
                    "assessment_id BIGINT NOT NULL, " +
                    "acquired_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "last_activity_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "expires_at DATETIME NOT NULL, " +
                    "PRIMARY KEY (id), " +
                    "UNIQUE KEY uq_ai_capacity_session (session_id), " +
                    "UNIQUE KEY uq_ai_capacity_student (student_id), " +
                    "KEY idx_ai_capacity_assessment (assessment_id), " +
                    "KEY idx_ai_capacity_expiry (expires_at) " +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
                // Per-student AssessmentAttempt lifecycle (V035). One row per attempt:
                // attempt number, booking ref, lifecycle timestamps, the FROZEN per-attempt
                // question set (question_set_json), device/session binding, and a parent
                // link so a REATTEMPT preserves the previous attempt instead of deleting it.
                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS assessment_attempts (" +
                    "attempt_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "assessment_id BIGINT NOT NULL, " +
                    "student_id INT NOT NULL, " +
                    "attempt_number INT NOT NULL, " +
                    "status VARCHAR(32) NOT NULL, " +
                    "slot_id BIGINT NULL, " +
                    "parent_attempt_id BIGINT NULL, " +
                    "question_set_json LONGTEXT NULL, " +
                    "device_hash VARCHAR(128) NULL, " +
                    "session_token_hash VARCHAR(128) NULL, " +
                    "result_id BIGINT NULL, " +
                    "booked_at DATETIME NULL, " +
                    "started_at DATETIME NULL, " +
                    "deadline_at DATETIME NULL, " +
                    "submitted_at DATETIME NULL, " +
                    "evaluated_at DATETIME NULL, " +
                    "completed_at DATETIME NULL, " +
                    "PRIMARY KEY (attempt_id), " +
                    "UNIQUE KEY uq_attempt (assessment_id, student_id, attempt_number), " +
                    "KEY idx_attempt_student (student_id), " +
                    "KEY idx_attempt_slot (slot_id), " +
                    "KEY idx_attempt_status (status), " +
                    "CONSTRAINT fk_attempt_assessment FOREIGN KEY (assessment_id) REFERENCES assessments (assessment_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_attempt_student FOREIGN KEY (student_id) REFERENCES users (user_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_attempt_slot FOREIGN KEY (slot_id) REFERENCES assessment_slots (slot_id) ON DELETE SET NULL, " +
                    "CONSTRAINT fk_attempt_parent FOREIGN KEY (parent_attempt_id) REFERENCES assessment_attempts (attempt_id) ON DELETE SET NULL, " +
                    "CONSTRAINT fk_attempt_result FOREIGN KEY (result_id) REFERENCES assessment_results (result_id) ON DELETE SET NULL " +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");

                // Per-window booking capacity (NULL = legacy global total_slots cap).
                ensureColumn(jdbcTemplate, "assessments", "capacity_per_slot", "INT NULL");

                // Attempt numbering must be unique per (assessment, student). This key is
                // declared in the CREATE TABLE above, but an install whose table was
                // created before that declaration never receives it. Without it two
                // concurrent/retried bookings can persist the same attempt_number, which
                // makes findTopBy...OrderByAttemptNumberDesc (used to chain parentAttempt)
                // non-deterministic and can overwrite a reattempt's lineage. Idempotent:
                // no-op when the index already exists, and a no-op-with-warning if legacy
                // duplicate rows would block the ALTER.
                ensureUniqueIndex(jdbcTemplate, "assessment_attempts", "uq_attempt",
                        "assessment_id, student_id, attempt_number");

                // Time extension support: the effective deadline and total extension
                // minutes on the attempt, and the immutable audit table.
                ensureColumn(jdbcTemplate, "assessment_attempts", "effective_deadline_at", "DATETIME NULL");
                ensureColumn(jdbcTemplate, "assessment_attempts", "total_extension_minutes", "INT NOT NULL DEFAULT 0");
                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS time_extensions (" +
                    "extension_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "attempt_id BIGINT NOT NULL, " +
                    "original_deadline DATETIME NOT NULL, " +
                    "extension_minutes INT NOT NULL, " +
                    "new_deadline DATETIME NOT NULL, " +
                    "reason TEXT NULL, " +
                    "granted_by VARCHAR(255) NOT NULL, " +
                    "granted_at DATETIME NOT NULL, " +
                    "is_latest TINYINT(1) NOT NULL DEFAULT 1, " +
                    "extension_scope VARCHAR(20) NOT NULL DEFAULT 'INDIVIDUAL', " +
                    "slot_id BIGINT NULL, " +
                    "PRIMARY KEY (extension_id), " +
                    "KEY idx_time_ext_attempt (attempt_id), " +
                    "KEY idx_time_ext_slot (slot_id), " +
                    "CONSTRAINT fk_time_ext_attempt FOREIGN KEY (attempt_id) " +
                    "  REFERENCES assessment_attempts (attempt_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_time_ext_slot FOREIGN KEY (slot_id) " +
                    "  REFERENCES assessment_slots (slot_id) ON DELETE SET NULL" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
                // Ensure extension_scope column exists on pre-existing time_extensions tables
                ensureColumn(jdbcTemplate, "time_extensions", "extension_scope", "VARCHAR(20) NOT NULL DEFAULT 'INDIVIDUAL'");
                ensureColumn(jdbcTemplate, "time_extensions", "slot_id", "BIGINT NULL");

                // Attempt-scoped artifacts so a reattempt never mixes data from prior tries.
                ensureColumn(jdbcTemplate, "assessment_submissions", "attempt_id", "BIGINT NULL");
                ensureColumn(jdbcTemplate, "assessment_results", "attempt_id", "BIGINT NULL");
                ensureColumn(jdbcTemplate, "proctoring_sessions", "attempt_id", "BIGINT NULL");

                // Submissions are now scoped per attempt: idempotency is
                // (assessment, question, student, attempt). The old cross-attempt unique
                // index would collide when a reattempt saves the same question, so it is
                // dropped and recreated attempt-scoped. The unique attempt index is the
                // cross-instance safety net for duplicate finish/reattempt rows.
                try {
                    jdbcTemplate.execute("ALTER TABLE assessment_submissions DROP INDEX uq_assessment_submissions_question");
                } catch (Exception ex) {
                    log.warn("Could not drop legacy uq_assessment_submissions_question: {}", ex.getMessage());
                }
                ensureUniqueIndex(jdbcTemplate, "assessment_submissions",
                        "uq_assessment_submissions_attempt_question", "assessment_id, question_id, student_id, attempt_id");

                // Backfill one COMPLETED attempt row per existing result (idempotent),
                // then attach historical submissions/results/sessions to their attempt.
                jdbcTemplate.execute("INSERT INTO assessment_attempts " +
                    "(assessment_id, student_id, attempt_number, status, result_id, completed_at, submitted_at, evaluated_at, booked_at) " +
                    "SELECT r.assessment_id, r.student_id, r.attempt_number, 'COMPLETED', r.result_id, r.completed_at, r.completed_at, r.completed_at, r.completed_at " +
                    "FROM assessment_results r WHERE NOT EXISTS (SELECT 1 FROM assessment_attempts a " +
                    "WHERE a.assessment_id = r.assessment_id AND a.student_id = r.student_id AND a.attempt_number = r.attempt_number)");
                jdbcTemplate.execute("UPDATE assessment_submissions s JOIN (" +
                    "SELECT s2.submission_id, MAX(a.attempt_id) AS attempt_id FROM assessment_submissions s2 " +
                    "JOIN assessment_results r ON r.assessment_id = s2.assessment_id AND r.student_id = s2.student_id " +
                    "JOIN assessment_attempts a ON a.assessment_id = r.assessment_id AND a.student_id = r.student_id AND a.attempt_number = r.attempt_number " +
                    "GROUP BY s2.submission_id) x ON x.submission_id = s.submission_id SET s.attempt_id = x.attempt_id");
                jdbcTemplate.execute("UPDATE assessment_results r " +
                    "JOIN assessment_attempts a ON a.assessment_id = r.assessment_id AND a.student_id = r.student_id AND a.attempt_number = r.attempt_number " +
                    "SET r.attempt_id = a.attempt_id");
                jdbcTemplate.execute("UPDATE proctoring_sessions ps JOIN (" +
                    "SELECT ps2.session_id, MAX(a.attempt_id) AS attempt_id FROM proctoring_sessions ps2 " +
                    "JOIN assessment_results r ON r.assessment_id = ps2.assessment_id AND r.student_id = ps2.student_id " +
                    "JOIN assessment_attempts a ON a.assessment_id = r.assessment_id AND a.student_id = r.student_id AND a.attempt_number = r.attempt_number " +
                    "GROUP BY ps2.session_id) x ON x.session_id = ps.session_id SET ps.attempt_id = x.attempt_id");

                jdbcTemplate.execute("INSERT INTO system_settings (id, enable_self_registration, enable_google_auth) " +
                    "VALUES (1, 1, 0) ON DUPLICATE KEY UPDATE id = id");
                // V065: Admin-configurable retention (hours) for auto-cleanup of EXPIRED
                // booking slots + their student bookings. Read by BookingEngine's hourly
                // cleanup sweep; 0/negative disables auto-cleanup.
                ensureColumn(jdbcTemplate, "system_settings", "booking_slot_cleanup_hours", "INT NOT NULL DEFAULT 24");

                // V066: immutable booking-slot window snapshot on the attempt. The booking
                // retention sweep (V065) and the assessment/course delete cascades remove
                // student_bookings, so the historical timeline has to live on the attempt
                // row (deadline_at already holds the slot end). Best-effort backfill from
                // the bookings that still exist; readers fall back for the rest.
                ensureColumn(jdbcTemplate, "assessment_attempts", "slot_start_at", "DATETIME NULL");
                try {
                    // Same deterministic match as V066: NOT on booked_at (the booking and the
                    // attempt are timestamped by two separate now() reads), but on the window
                    // itself — a slot whose end equals the attempt's deadline_at, then the
                    // assessment's duration, then booking-time proximity. student_bookings is
                    // not the update target, so the correlated subquery is legal.
                    jdbcTemplate.execute("UPDATE assessment_attempts a " +
                        "JOIN student_bookings b ON b.booking_id = (" +
                        "  SELECT b2.booking_id FROM student_bookings b2 " +
                        "  JOIN booking_slots s2 ON s2.slot_id = b2.slot_id " +
                        "  WHERE b2.student_id = a.student_id AND b2.assessment_id = a.assessment_id " +
                        "    AND s2.start_datetime IS NOT NULL " +
                        "  ORDER BY (s2.end_datetime <=> a.deadline_at) DESC, " +
                        "    (TIMESTAMPDIFF(MINUTE, s2.start_datetime, s2.end_datetime) = " +
                        "      (SELECT a2.duration_minutes FROM assessments a2 WHERE a2.assessment_id = a.assessment_id)) DESC, " +
                        "    ABS(TIMESTAMPDIFF(SECOND, b2.booked_at, a.booked_at)) ASC, b2.booked_at DESC LIMIT 1) " +
                        "JOIN booking_slots s ON s.slot_id = b.slot_id " +
                        "SET a.slot_start_at = s.start_datetime " +
                        "WHERE a.slot_start_at IS NULL AND s.start_datetime IS NOT NULL");
                } catch (Exception ex) {
                    log.warn("V066 slot_start_at backfill skipped: {}", ex.getMessage());
                }

                // ─── V037: Level-wise Learning and Assessment Flow ──────────────
                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS course_levels (" +
                    "level_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "course_id INT NOT NULL, " +
                    "level_number INT NOT NULL, " +
                    "title VARCHAR(255) NOT NULL, " +
                    "description TEXT NULL, " +
                    "status VARCHAR(30) NOT NULL DEFAULT 'DRAFT', " +
                    "pass_marks INT NOT NULL DEFAULT 60, " +
                    "attempt_limit INT NULL, " +
                    "requires_approval TINYINT(1) NOT NULL DEFAULT 0, " +
                    "quiz_pass_percent DOUBLE NOT NULL DEFAULT 60.0, " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "updated_at DATETIME NULL, " +
                    "PRIMARY KEY (level_id), " +
                    "UNIQUE KEY uq_course_level_number (course_id, level_number), " +
                    "KEY idx_course_levels_course (course_id), " +
                    "CONSTRAINT fk_course_levels_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS level_progress (" +
                    "id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "level_id BIGINT NOT NULL, " +
                    "student_id INT NOT NULL, " +
                    "course_id INT NOT NULL, " +
                    "learning_status VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED', " +
                    "quiz_status VARCHAR(20) NOT NULL DEFAULT 'LOCKED', " +
                    "assessment_status VARCHAR(20) NOT NULL DEFAULT 'LOCKED', " +
                    "level_status VARCHAR(30) NOT NULL DEFAULT 'LOCKED', " +
                    "overall_status VARCHAR(30) NOT NULL DEFAULT 'NOT_STARTED', " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "updated_at DATETIME NULL, " +
                    "completed_at DATETIME NULL, " +
                    "PRIMARY KEY (id), " +
                    "UNIQUE KEY uq_level_progress (level_id, student_id), " +
                    "KEY idx_lp_student (student_id), " +
                    "KEY idx_lp_course (course_id), " +
                    "KEY idx_lp_level_status (level_id, level_status), " +
                    "CONSTRAINT fk_lp_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_lp_student FOREIGN KEY (student_id) REFERENCES users (user_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_lp_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                // V062: Reattempt/Override structural redesign. The reattempt-approval
                // flow is fully removed — reattempt eligibility is AUTOMATIC (per-cycle
                // attempt cap re-opens on failure; at the per-cycle max the level's
                // LEARNING + QUIZ auto-reset for a fresh cycle). No reattempt_requests
                // table is ever created again; the live V062 migration drops any
                // pre-existing table. Per-cycle vs total attempt counters now live on
                // level_progress, and each assessment_attempt is tagged with its cycle.
                jdbcTemplate.execute("DROP TABLE IF EXISTS reattempt_requests");
                ensureColumn(jdbcTemplate, "level_progress", "current_attempt_cycle", "INT NOT NULL DEFAULT 1");
                ensureColumn(jdbcTemplate, "level_progress", "current_cycle_attempt_count", "INT NOT NULL DEFAULT 0");
                ensureColumn(jdbcTemplate, "level_progress", "total_attempt_count", "INT NOT NULL DEFAULT 0");
                ensureColumn(jdbcTemplate, "assessment_attempts", "attempt_cycle", "INT NOT NULL DEFAULT 1");

                // Add level_id FK columns to existing tables (nullable for backward compat)
                ensureColumn(jdbcTemplate, "modules", "level_id", "BIGINT NULL");
                ensureColumn(jdbcTemplate, "quizzes", "level_id", "BIGINT NULL");
                ensureColumn(jdbcTemplate, "assessments", "level_id", "BIGINT NULL");
                ensureColumn(jdbcTemplate, "quizattempts", "level_id", "BIGINT NULL");
                ensureColumn(jdbcTemplate, "quizattempts", "course_id", "INT NULL");

                // Add FK constraints (idempotent — ignore if already exists)
                try { jdbcTemplate.execute("ALTER TABLE modules ADD CONSTRAINT fk_modules_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL"); } catch (Exception ex) { log.debug("FK modules.level_id already exists"); }
                try { jdbcTemplate.execute("ALTER TABLE quizzes ADD CONSTRAINT fk_quizzes_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL"); } catch (Exception ex) { log.debug("FK quizzes.level_id already exists"); }
                try { jdbcTemplate.execute("ALTER TABLE assessments ADD CONSTRAINT fk_assessments_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL"); } catch (Exception ex) { log.debug("FK assessments.level_id already exists"); }
                try { jdbcTemplate.execute("ALTER TABLE quizattempts ADD CONSTRAINT fk_qa_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL"); } catch (Exception ex) { log.debug("FK quizattempts.level_id already exists"); }
                try { jdbcTemplate.execute("ALTER TABLE quizattempts ADD CONSTRAINT fk_qa_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE SET NULL"); } catch (Exception ex) { log.debug("FK quizattempts.course_id already exists"); }

                // Add indexes
                ensureIndex(jdbcTemplate, "modules", "idx_modules_level", "level_id");
                ensureIndex(jdbcTemplate, "quizzes", "idx_quizzes_level", "level_id");
                ensureIndex(jdbcTemplate, "assessments", "idx_assessments_level", "level_id");
                ensureIndex(jdbcTemplate, "quizattempts", "idx_qa_level", "level_id");
                ensureIndex(jdbcTemplate, "quizattempts", "idx_qa_course", "course_id");

                // V041: Concepts list on levels (JSON string; one concept per entry)
                ensureColumn(jdbcTemplate, "course_levels", "concepts", "TEXT NULL");

                // V058: Canonical progression status + immutable audit history.
                // progress_status holds the canonical CLEARED/NOT_CLEARED/BLOCKED decision
                // (LOCKED is only ever a derived access state, never persisted here).
                ensureColumn(jdbcTemplate, "level_progress", "progress_status", "VARCHAR(20) NOT NULL DEFAULT 'NOT_CLEARED'");
                // Backfill legacy COMPLETED rows to CLEARED (idempotent — only touches NOT_CLEARED rows).
                jdbcTemplate.update("UPDATE level_progress SET progress_status = 'CLEARED', updated_at = COALESCE(updated_at, NOW()) WHERE level_status = 'COMPLETED' AND progress_status = 'NOT_CLEARED'");
                ensureIndex(jdbcTemplate, "level_progress", "idx_lp_progress_status", "course_id, progress_status");

                // V063: Fetch index on student_bookings.allocated_allocation_id so the
                // booking lane-capacity count (FOR UPDATE) scans only its own allocation's
                // b-tree range instead of a full PRIMARY scan — prevents cross-allocation
                // next-key-lock deadlocks (SQL 1213) under concurrent multi-lane bursts.
                ensureIndex(jdbcTemplate, "student_bookings", "idx_student_bookings_alloc_slot", "allocated_allocation_id");

                // V066: Booking Availability (opens_at) + Booking Closes At (closes_at) on
                // booking_slots. opens_at is the booking window's start (students may book
                // only from opens_at), strictly separate from the slot's start_datetime
                // (Slot Date) and the venue schedule's daily hours. Isolated in its own
                // try so a missing/legacy booking_slots table cannot abort the other guards.
                try {
                    jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS booking_slots (" +
                        "slot_id BIGINT NOT NULL AUTO_INCREMENT, " +
                        "start_datetime DATETIME NOT NULL, " +
                        "end_datetime DATETIME NOT NULL, " +
                        "duration_minutes INT NOT NULL, " +
                        "max_capacity INT NOT NULL, " +
                        "booked_count INT NOT NULL DEFAULT 0, " +
                        "opens_at DATETIME NOT NULL, " +
                        "closes_at DATETIME NULL, " +
                        "status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE', " +
                        "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                        "updated_at DATETIME NULL, " +
                        "PRIMARY KEY (slot_id), " +
                        "UNIQUE KEY uq_booking_slot_window (start_datetime, end_datetime, duration_minutes), " +
                        "KEY idx_bs_status (status)" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                    ensureColumn(jdbcTemplate, "booking_slots", "opens_at", "DATETIME NULL");
                    ensureColumn(jdbcTemplate, "booking_slots", "closes_at", "DATETIME NULL");
                    // opens_at is NOT NULL in the entity — backfill any legacy null to the
                    // slot's own start (open at start = immediately bookable) then tighten.
                    jdbcTemplate.update("UPDATE booking_slots SET opens_at = start_datetime WHERE opens_at IS NULL");
                    try {
                        jdbcTemplate.execute("ALTER TABLE booking_slots MODIFY COLUMN opens_at DATETIME NOT NULL");
                    } catch (Exception ex) {
                        log.warn("Could not set NOT NULL on booking_slots.opens_at: {}", ex.getMessage());
                    }
                    // Availability queries filter (status, opens_at) against :now on every
                    // student slot listing — index keeps that off a table scan.
                    ensureIndex(jdbcTemplate, "booking_slots", "idx_bs_status_opens", "status, opens_at");
                } catch (Exception ex) {
                    log.warn("Could not ensure booking_slots Open At schema: {}", ex.getMessage());
                }

                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS student_level_status_history (" +
                    "history_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "student_id INT NOT NULL, " +
                    "course_id INT NOT NULL, " +
                    "level_id BIGINT NOT NULL, " +
                    "previous_status VARCHAR(20) NULL, " +
                    "new_status VARCHAR(20) NOT NULL, " +
                    "change_source VARCHAR(20) NOT NULL, " +
                    "changed_by INT NULL, " +
                    "reason TEXT NULL, " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "PRIMARY KEY (history_id), " +
                    "KEY idx_slsh_student (student_id), " +
                    "KEY idx_slsh_course (course_id), " +
                    "KEY idx_slsh_level (level_id), " +
                    "KEY idx_slsh_status (new_status), " +
                    "CONSTRAINT fk_slsh_student FOREIGN KEY (student_id) REFERENCES users (user_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_slsh_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_slsh_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_slsh_changed FOREIGN KEY (changed_by) REFERENCES users (user_id) ON DELETE SET NULL" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                // V042: Course image (thumbnail) for course photo upload feature
                ensureColumn(jdbcTemplate, "courses", "thumbnail", "VARCHAR(500) NULL");
                jdbcTemplate.update("UPDATE courses SET thumbnail = '/courses/backend-architecture.svg' WHERE title LIKE '%Backend Architecture%'");

                // V038: Questions-Per-Attempt (QPA) on quizzes
                ensureColumn(jdbcTemplate, "quizzes", "questions_per_attempt", "INT NULL");
                ensureColumn(jdbcTemplate, "quizattempts", "submitted_at", "DATETIME NULL");

                // Quiz timer: instructor-configured duration + per-attempt start/deadline
                ensureColumn(jdbcTemplate, "quizzes", "duration_minutes", "INT NULL");
                ensureColumn(jdbcTemplate, "quizattempts", "started_at", "DATETIME NULL");
                ensureColumn(jdbcTemplate, "quizattempts", "deadline_at", "DATETIME NULL");

                // V064: Level quizzes have no module — allow Quizzes.module_id to be NULL.
                ensureColumnNullable(jdbcTemplate, "quizzes", "module_id", "INT");

                // V038: per-attempt frozen question set
                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS quiz_attempt_questions (" +
                    "id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "attempt_id BIGINT NOT NULL, " +
                    "question_id BIGINT NOT NULL, " +
                    "position INT NOT NULL DEFAULT 0, " +
                    "student_answer TEXT NULL, " +
                    "PRIMARY KEY (id), " +
                    "UNIQUE KEY uq_qa_question (attempt_id, question_id), " +
                    "KEY idx_qaq_attempt (attempt_id), " +
                    "KEY idx_qaq_question (question_id), " +
                    "CONSTRAINT fk_qaq_attempt FOREIGN KEY (attempt_id) REFERENCES quizattempts (attempt_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_qaq_question FOREIGN KEY (question_id) REFERENCES questions (question_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                // V042: Venue-capacity and priority-based booking system tables.
                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS venues (" +
                    "venue_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "name VARCHAR(100) NOT NULL, " +
                    "physical_capacity INT NOT NULL, " +
                    "priority INT NOT NULL DEFAULT 0, " +
                    "enabled BOOLEAN NOT NULL DEFAULT TRUE, " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "updated_at DATETIME NULL, " +
                    "PRIMARY KEY (venue_id)" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS venue_allocations (" +
                    "allocation_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "venue_id BIGINT NOT NULL, " +
                    "name VARCHAR(150) NOT NULL, " +
                    "capacity INT NOT NULL, " +
                    "priority INT NOT NULL DEFAULT 0, " +
                    "enabled BOOLEAN NOT NULL DEFAULT TRUE, " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "updated_at DATETIME NULL, " +
                    "PRIMARY KEY (allocation_id), " +
                    "CONSTRAINT fk_va_venue FOREIGN KEY (venue_id) REFERENCES venues(venue_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS allocation_eligibilities (" +
                    "eligibility_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "allocation_id BIGINT NOT NULL, " +
                    "course_id INT NULL, " +
                    "level_id BIGINT NULL, " +
                    "assessment_id BIGINT NULL, " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "PRIMARY KEY (eligibility_id), " +
                    "CONSTRAINT fk_ae_allocation FOREIGN KEY (allocation_id) REFERENCES venue_allocations(allocation_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS allocation_schedules (" +
                    "schedule_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "allocation_id BIGINT NOT NULL, " +
                    "slot_duration_minutes INT NOT NULL, " +
                    "daily_start_time TIME NOT NULL, " +
                    "daily_end_time TIME NOT NULL, " +
                    "start_date DATE NULL, " +
                    "end_date DATE NULL, " +
                    "booking_opens_at DATETIME NOT NULL, " +
                    "enabled BOOLEAN NOT NULL DEFAULT TRUE, " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "updated_at DATETIME NULL, " +
                    "PRIMARY KEY (schedule_id), " +
                    "CONSTRAINT fk_as_allocation FOREIGN KEY (allocation_id) REFERENCES venue_allocations(allocation_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                // V048: Configurable break/interval between consecutive slots.
                ensureColumn(jdbcTemplate, "allocation_schedules", "slot_interval_minutes", "INT NOT NULL DEFAULT 0");

                // V044: Student bookings table.
                // The `slot_id`, allocated_venue_name and allocated_allocation_id columns applied
                // by Hibernate (ddl-auto=update) / V051 migration.
                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS student_bookings (" +
                    "booking_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "student_id INT NOT NULL, " +
                    "assessment_id BIGINT NOT NULL, " +
                    "course_id INT NOT NULL, " +
                    "level_id BIGINT NULL, " +
                    "status VARCHAR(20) NOT NULL DEFAULT 'BOOKED', " +
                    "booked_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "updated_at DATETIME NULL, " +
                    "PRIMARY KEY (booking_id), " +
                    "CONSTRAINT fk_sb_student FOREIGN KEY (student_id) REFERENCES users(user_id), " +
                    "CONSTRAINT fk_sb_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(assessment_id), " +
                    "CONSTRAINT fk_sb_course FOREIGN KEY (course_id) REFERENCES courses(course_id)" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                // V045: Add booking_id to assessment_attempts.
                ensureColumn(jdbcTemplate, "assessment_attempts", "booking_id", "BIGINT NULL");

                // V049: DB-level duplicate-active-booking prevention.
                // Generated column is "STUDENT_ID:ASSESSMENT_ID" for active statuses, NULL otherwise.
                // NULL values never collide in MySQL unique indexes, so expired/cancelled rows stay
                // re-bookable while duplicate ACTIVE bookings per (student, assessment) are impossible,
                // even under concurrent Book Slot requests.
                ensureGeneratedColumn(jdbcTemplate, "student_bookings", "active_booking_key",
                        "VARCHAR(64) GENERATED ALWAYS AS (CASE status WHEN 'BOOKED' THEN CONCAT(student_id, ':', assessment_id) "
                        + "WHEN 'CONFIRMED' THEN CONCAT(student_id, ':', assessment_id) "
                        + "WHEN 'CHECKED_IN' THEN CONCAT(student_id, ':', assessment_id) "
                        + "WHEN 'IN_PROGRESS' THEN CONCAT(student_id, ':', assessment_id) ELSE NULL END) STORED");
                ensureUniqueIndex(jdbcTemplate, "student_bookings", "uq_student_bookings_active", "active_booking_key");

                // ─── V056: Assessment Sections (multi-section architecture) ───────
                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS assessment_sections (" +
                    "section_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "assessment_id BIGINT NOT NULL, " +
                    "title VARCHAR(200) NOT NULL, " +
                    "description TEXT NULL, " +
                    "category_id BIGINT NULL, " +
                    "type_id BIGINT NULL, " +
                    "display_order INT NOT NULL DEFAULT 1, " +
                    "navigation_mode VARCHAR(20) NOT NULL DEFAULT 'FREE', " +
                    "enabled BOOLEAN NOT NULL DEFAULT TRUE, " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "updated_at DATETIME NULL, " +
                    "PRIMARY KEY (section_id), " +
                    "UNIQUE KEY uq_section_assessment_order (assessment_id, display_order), " +
                    "KEY idx_section_assessment (assessment_id), " +
                    "KEY idx_section_category (category_id), " +
                    "KEY idx_section_type (type_id), " +
                    "CONSTRAINT fk_section_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(assessment_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_section_category FOREIGN KEY (category_id) REFERENCES assessment_categories(category_id) ON DELETE SET NULL, " +
                    "CONSTRAINT fk_section_type FOREIGN KEY (type_id) REFERENCES assessment_types(type_id) ON DELETE SET NULL" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                // Add section_id FK to assessment_questions (nullable for backward compat)
                ensureColumn(jdbcTemplate, "assessment_questions", "section_id", "BIGINT NULL");
                ensureIndex(jdbcTemplate, "assessment_questions", "idx_aq_section", "section_id");
                try { jdbcTemplate.execute("ALTER TABLE assessment_questions ADD CONSTRAINT fk_aq_section FOREIGN KEY (section_id) REFERENCES assessment_sections(section_id) ON DELETE SET NULL"); } catch (Exception ex) { log.debug("FK assessment_questions.section_id already exists"); }

                // V070: per-section attempt clock that enforces time_limit_minutes.
                // Own try/catch: the block above is one big try that swallows sibling
                // failures, so a failure here must not be reported as the section work
                // having succeeded.
                try {
                    jdbcTemplate.execute(
                        "CREATE TABLE IF NOT EXISTS assessment_section_progress (" +
                        "progress_id BIGINT NOT NULL AUTO_INCREMENT, " +
                        "attempt_id BIGINT NOT NULL, " +
                        "section_id BIGINT NOT NULL, " +
                        "time_spent_seconds INT NOT NULL DEFAULT 0, " +
                        "time_limit_expired BOOLEAN NOT NULL DEFAULT FALSE, " +
                        "completed BOOLEAN NOT NULL DEFAULT FALSE, " +
                        "last_entered_at DATETIME NULL, " +
                        "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                        "updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP, " +
                        "PRIMARY KEY (progress_id), " +
                        "UNIQUE KEY uq_section_progress_attempt_section (attempt_id, section_id), " +
                        "KEY idx_section_progress_attempt (attempt_id), " +
                        "KEY idx_section_progress_section (section_id, attempt_id), " +
                        "CONSTRAINT fk_section_progress_attempt FOREIGN KEY (attempt_id) REFERENCES assessment_attempts(attempt_id) ON DELETE CASCADE, " +
                        "CONSTRAINT fk_section_progress_section FOREIGN KEY (section_id) REFERENCES assessment_sections(section_id) ON DELETE CASCADE" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                } catch (Exception ex) {
                    log.debug("assessment_section_progress already exists or is unavailable: {}", ex.getMessage());
                }

                // Auto-create one default section per existing assessment that has questions but no sections.
                jdbcTemplate.execute("INSERT IGNORE INTO assessment_sections (assessment_id, title, display_order, category_id, type_id, navigation_mode, enabled) " +
                    "SELECT a.assessment_id, a.title, 1, a.category_id, a.type_id, 'FREE', TRUE " +
                    "FROM assessments a " +
                    "WHERE EXISTS (SELECT 1 FROM assessment_questions q WHERE q.assessment_id = a.assessment_id) " +
                    "AND NOT EXISTS (SELECT 1 FROM assessment_sections s WHERE s.assessment_id = a.assessment_id)");

                // Migrate existing questions to the default section
                jdbcTemplate.execute("UPDATE assessment_questions q " +
                    "JOIN assessment_sections s ON s.assessment_id = q.assessment_id AND s.display_order = 1 " +
                    "SET q.section_id = s.section_id " +
                    "WHERE q.section_id IS NULL");

                // Code Review feature tables
                try {
                    jdbcTemplate.execute(
                        "CREATE TABLE IF NOT EXISTS code_reviews (" +
                        "id BIGINT NOT NULL AUTO_INCREMENT, " +
                        "student_id INT NOT NULL, " +
                        "instructor_id INT NULL, " +
                        "course_id INT NULL, " +
                        "assessment_id BIGINT NULL, " +
                        "result_id BIGINT NULL, " +
                        "title VARCHAR(255) NOT NULL, " +
                        "code_snippet LONGTEXT NOT NULL, " +
                        "language VARCHAR(50) NOT NULL DEFAULT 'java', " +
                        "reason LONGTEXT NOT NULL, " +
                        "status VARCHAR(30) NOT NULL DEFAULT 'OPEN', " +
                        "test_score DOUBLE NULL, " +
                        "test_max_score DOUBLE NULL, " +
                        "test_percentage DOUBLE NULL, " +
                        "test_passed BOOLEAN NULL, " +
                        "created_at DATETIME NOT NULL, " +
                        "updated_at DATETIME NOT NULL, " +
                        "PRIMARY KEY (id), " +
                        "KEY idx_cr_student (student_id), " +
                        "KEY idx_cr_instructor (instructor_id), " +
                        "KEY idx_cr_course (course_id), " +
                        "KEY idx_cr_assessment (assessment_id), " +
                        "KEY idx_cr_status (status)" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                    ensureColumn(jdbcTemplate, "code_reviews", "assessment_id", "BIGINT NULL");
                    ensureColumn(jdbcTemplate, "code_reviews", "result_id", "BIGINT NULL");
                    ensureColumn(jdbcTemplate, "code_reviews", "test_score", "DOUBLE NULL");
                    ensureColumn(jdbcTemplate, "code_reviews", "test_max_score", "DOUBLE NULL");
                    ensureColumn(jdbcTemplate, "code_reviews", "test_percentage", "DOUBLE NULL");
                    ensureColumn(jdbcTemplate, "code_reviews", "test_passed", "BOOLEAN NULL");
                } catch (Exception ex) {
                    log.debug("code_reviews table setup: {}", ex.getMessage());
                }

                try {
                    jdbcTemplate.execute(
                        "CREATE TABLE IF NOT EXISTS code_review_messages (" +
                        "id BIGINT NOT NULL AUTO_INCREMENT, " +
                        "review_id BIGINT NOT NULL, " +
                        "sender_id INT NOT NULL, " +
                        "message LONGTEXT NOT NULL, " +
                        "code_snippet LONGTEXT NULL, " +
                        "created_at DATETIME NOT NULL, " +
                        "PRIMARY KEY (id), " +
                        "KEY idx_crm_review (review_id), " +
                        "KEY idx_crm_sender (sender_id)" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                } catch (Exception ex) {
                    log.debug("code_review_messages table setup: {}", ex.getMessage());
                }

                // Ensure courses, assessments, and code reviews created by ADMIN are reallocated to the INSTRUCTOR
                try {
                    jdbcTemplate.execute(
                        "UPDATE courses c " +
                        "JOIN users u ON c.instructor_id = u.user_id " +
                        "SET c.instructor_id = (SELECT user_id FROM (SELECT user_id FROM users WHERE role = 'INSTRUCTOR' ORDER BY user_id ASC LIMIT 1) AS tmp_inst) " +
                        "WHERE u.role = 'ADMIN'");

                    jdbcTemplate.execute(
                        "UPDATE assessments a " +
                        "JOIN users u ON a.instructor_id = u.user_id " +
                        "SET a.instructor_id = (SELECT user_id FROM (SELECT user_id FROM users WHERE role = 'INSTRUCTOR' ORDER BY user_id ASC LIMIT 1) AS tmp_inst) " +
                        "WHERE u.role = 'ADMIN'");

                    jdbcTemplate.execute(
                        "UPDATE code_reviews cr " +
                        "SET cr.instructor_id = (SELECT user_id FROM (SELECT user_id FROM users WHERE role = 'INSTRUCTOR' ORDER BY user_id ASC LIMIT 1) AS tmp_inst) " +
                        "WHERE cr.instructor_id IN (SELECT user_id FROM (SELECT user_id FROM users WHERE role = 'ADMIN') AS tmp_admin) OR cr.instructor_id IS NULL");
                } catch (Exception ex) {
                    log.debug("reallocating admin courses/assessments/reviews to instructor: {}", ex.getMessage());
                }

            } catch (Exception ex) {
                log.warn("Schema migration guard skipped or partially applied: {}", ex.getMessage());
            }

            // V069: Per-section assessment settings. A multi-section assessment is ONE
            // assessment with MULTIPLE INDEPENDENTLY CONFIGURED SECTIONS, so these
            // settings must be settable per section. They are NULLABLE on purpose:
            // NULL means "inherit the assessment-level value", which keeps every
            // single-section assessment behaving exactly as before.
            // Own try/catch so a failure here cannot be masked by (or mask) the
            // block above.
            try {
                ensureColumn(jdbcTemplate, "assessment_sections", "max_marks", "DOUBLE NULL");
                ensureColumn(jdbcTemplate, "assessment_sections", "negative_marking", "DOUBLE NULL");
                ensureColumn(jdbcTemplate, "assessment_sections", "questions_per_attempt", "INT NULL");
                ensureColumn(jdbcTemplate, "assessment_sections", "time_limit_minutes", "INT NULL");
                ensureColumn(jdbcTemplate, "assessment_sections", "pass_marks", "DOUBLE NULL");
                ensureColumn(jdbcTemplate, "assessment_sections", "question_randomization_enabled", "BOOLEAN NULL");
                ensureColumn(jdbcTemplate, "assessment_sections", "available_from", "DATETIME NULL");
                ensureColumn(jdbcTemplate, "assessment_sections", "available_to", "DATETIME NULL");
            } catch (Exception ex) {
                log.warn("assessment_sections per-section settings guard skipped: {}", ex.getMessage());
            }
        };
    }

    private void dropLegacyUniqueIndexOnAssessmentSlots(JdbcTemplate jdbcTemplate) {
        List<String> candidateIndexes = jdbcTemplate.execute((ConnectionCallback<List<String>>) conn -> {
            List<String> toDrop = new ArrayList<>();
            String sql = "SELECT INDEX_NAME FROM information_schema.STATISTICS " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_slots' AND NON_UNIQUE = 0 " +
                    "GROUP BY INDEX_NAME " +
                    "HAVING SUM(CASE WHEN COLUMN_NAME = 'assessment_id' THEN 1 ELSE 0 END) > 0 " +
                    "   AND SUM(CASE WHEN COLUMN_NAME = 'student_id' THEN 1 ELSE 0 END) > 0 " +
                    "   AND COUNT(*) = 2";

            try (var ps = conn.prepareStatement(sql);
                 var rs = ps.executeQuery()) {
                while (rs.next()) {
                    String idx = rs.getString(1);
                    if (!"PRIMARY".equalsIgnoreCase(idx)) {
                        toDrop.add(idx);
                    }
                }
            }
            return toDrop;
        });

        if (candidateIndexes == null || candidateIndexes.isEmpty()) return;

        for (String idx : candidateIndexes) {
            try {
                jdbcTemplate.execute("ALTER TABLE assessment_slots DROP INDEX " + idx);
                log.info("Dropped legacy unique index assessment_slots.{}", idx);
            } catch (Exception ex) {
                log.warn("Could not drop legacy index {}: {}", idx, ex.getMessage());
            }
        }
    }

    private void ensureColumn(JdbcTemplate jdbcTemplate, String table, String column, String sqlType) {
        try {
            if (columnExists(jdbcTemplate, table, column)) {
                return;
            }
            String sql = "ALTER TABLE " + table + " ADD COLUMN " + column + " " + sqlType;
            jdbcTemplate.execute(sql);
            log.info("Added missing column {}.{}", table, column);
        } catch (Exception ex) {
            log.warn("Could not ensure column {}.{}: {}", table, column, ex.getMessage());
        }
    }

    /**
     * V049: Add a stored generated column if absent (used for the active-booking
     * uniqueness guard). The DDL string includes the GENERATED ALWAYS AS expression.
     */
    private void ensureGeneratedColumn(JdbcTemplate jdbcTemplate, String table, String column, String generatedDdl) {
        try {
            if (columnExists(jdbcTemplate, table, column)) {
                return;
            }
            String sql = "ALTER TABLE " + table + " ADD COLUMN " + column + " " + generatedDdl;
            jdbcTemplate.execute(sql);
            log.info("Added missing generated column {}.{}", table, column);
        } catch (Exception ex) {
            log.warn("Could not ensure generated column {}.{}: {}", table, column, ex.getMessage());
        }
    }

    /**
     * V068: Align an existing column's DEFAULT with the application's own default.
     * Only the column default is changed — no existing row is rewritten, so any
     * instructor-configured value in that column is preserved. Used for
     * {@code assessments.pass_marks}, whose default of 100 made the absolute
     * passing marks equal the total marks.
     */
    private void ensureColumnDefault(JdbcTemplate jdbcTemplate, String table, String column, String defaultLiteral) {
        try {
            if (!columnExists(jdbcTemplate, table, column)) {
                return;
            }
            ConnectionCallback<String> callback = (conn) -> {
                try (java.sql.PreparedStatement ps = conn.prepareStatement(
                        "SELECT COLUMN_DEFAULT FROM information_schema.COLUMNS "
                                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?")) {
                    ps.setString(1, table);
                    ps.setString(2, column);
                    try (java.sql.ResultSet rs = ps.executeQuery()) {
                        return rs.next() ? rs.getString(1) : null;
                    }
                }
                catch (java.sql.SQLException e) {
                    throw new IllegalStateException("Failed to read default for " + table + "." + column, e);
                }
            };
            String current = jdbcTemplate.execute(callback);
            if (defaultLiteral.equals(current)) {
                return;
            }
            // The column type is preserved by restating it; callers only use this for
            // simple scalar columns.
            String sql = "ALTER TABLE " + table + " MODIFY COLUMN " + column + " INT NOT NULL DEFAULT " + defaultLiteral;
            jdbcTemplate.execute(sql);
            log.info("Aligned default of {}.{} from {} to {}", table, column, current, defaultLiteral);
        } catch (Exception ex) {
            log.warn("Could not align default for {}.{}: {}", table, column, ex.getMessage());
        }
    }

    private boolean columnExists(JdbcTemplate jdbcTemplate, String table, String column) {
        ConnectionCallback<Boolean> callback = (conn) -> {
            DatabaseMetaData meta = conn.getMetaData();
            return exists(meta, table, column)
                    || exists(meta, table.toUpperCase(), column.toUpperCase())
                    || exists(meta, table.toLowerCase(), column.toLowerCase());
        };
        return Boolean.TRUE.equals(jdbcTemplate.execute(callback));
    }

    private boolean exists(DatabaseMetaData meta, String table, String column) {
        try (ResultSet rs = meta.getColumns(null, null, table, column)) {
            return rs.next();
        } catch (Exception ex) {
            return false;
        }
    }

    private void ensureColumnNotNull(JdbcTemplate jdbcTemplate, String table, String column) {
        try {
            jdbcTemplate.execute("ALTER TABLE " + table + " MODIFY COLUMN " + column + " VARCHAR(255) NOT NULL");
            log.info("Set NOT NULL constraint on {}.{}", table, column);
        } catch (Exception ex) {
            log.warn("Could not set NOT NULL on {}.{}: {}", table, column, ex.getMessage());
        }
    }

    private void ensureColumnNullable(JdbcTemplate jdbcTemplate, String table, String column, String columnType) {
        try {
            jdbcTemplate.execute("ALTER TABLE " + table + " MODIFY COLUMN " + column + " " + columnType + " NULL");
            log.info("Made {}.{} nullable", table, column);
        } catch (Exception ex) {
            log.warn("Could not make {}.{} nullable: {}", table, column, ex.getMessage());
        }
    }

    private void ensureUniqueIndex(JdbcTemplate jdbcTemplate, String table, String indexName, String columns) {
        if (indexExists(jdbcTemplate, table, indexName)) {
            return;
        }
        try {
            jdbcTemplate.execute("ALTER TABLE " + table + " ADD UNIQUE INDEX " + indexName + " (" + columns + ")");
            log.info("Added unique index {}.{} on ({})", table, indexName, columns);
        } catch (Exception ex) {
            log.warn("Could not add unique index {}.{}: {}", table, indexName, ex.getMessage());
        }
    }

    private void ensureIndex(JdbcTemplate jdbcTemplate, String table, String indexName, String column) {
        if (indexExists(jdbcTemplate, table, indexName)) {
            return;
        }
        try {
            jdbcTemplate.execute("CREATE INDEX " + indexName + " ON " + table + " (" + column + ")");
            log.info("Added index {}.{} on ({})", table, indexName, column);
        } catch (Exception ex) {
            log.warn("Could not add index {}.{}: {}", table, indexName, ex.getMessage());
        }
    }

    private boolean indexExists(JdbcTemplate jdbcTemplate, String table, String indexName) {
        ConnectionCallback<Boolean> callback = (conn) -> {
            String sql = "SELECT COUNT(*) FROM information_schema.STATISTICS " +
                    "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND INDEX_NAME = ?";
            try (var ps = conn.prepareStatement(sql)) {
                ps.setString(1, table);
                ps.setString(2, indexName);
                try (var rs = ps.executeQuery()) {
                    return rs.next() && rs.getInt(1) > 0;
                }
            }
        };
        return Boolean.TRUE.equals(jdbcTemplate.execute(callback));
    }
}
