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

/**
 * Idempotent runtime schema guards for a database that Hibernate only VALIDATES.
 *
 * <p><b>Why this class exists.</b> The backend runs with
 * {@code spring.jpa.hibernate.ddl-auto=validate}, so Hibernate never alters the schema.
 * Anything the entities or the queries need that a SQL migration has not applied yet —
 * missing columns, indexes, generated columns, foreign-key delete rules, and the tables
 * the application maintains for itself — is added here on startup.</p>
 *
 * <p><b>The guard contract (ADM-16) — read before adding a statement.</b> Every statement
 * in the chain is issued through {@link #safeExecute}, {@link #safeUpdate} or one of the
 * {@code ensure*} helpers, each of which catches, classifies and logs its own failure. A
 * guard that legitimately cannot apply to a given database (a legacy table that no longer
 * exists, an FK that is already correct, a column {@code ddl-auto} created differently)
 * therefore degrades to one log line instead of aborting the chain. This is load-bearing,
 * not defensive style: the block used to be one giant try/catch, and a single failing
 * legacy statement silently skipped every guard below it — including the
 * {@code ai_capacity_leases} table, which left the AI capacity reconciler warning every
 * 60 seconds about a missing table. <b>Never add a bare
 * {@code jdbcTemplate.execute(...)} / {@code update(...)} to the chain.</b> If a statement
 * must succeed for the application to be correct, express that requirement in the entity
 * mapping (so {@code validate} enforces it), not here.</p>
 *
 * <p><b>Canonical bootstrap order.</b> The repository ships migrations, not a base schema:
 * V001…V085 (with four unused numbers) are ALTERs/CREATEs that assume the core tables
 * already exist. On a fresh volume the supported order is (1) boot once with
 * {@code SPRING_JPA_HIBERNATE_DDL_AUTO=create} so Hibernate emits the base model (or
 * restore a baseline dump of the same model), (2) restart with {@code validate} and let
 * this class apply the guards, (3) apply any migration file that is not mirrored here.
 * See {@code document/schema-bootstrap.md} for the full procedure and the benign warning
 * lines a fresh database produces.</p>
 *
 * <p><b>Database scope.</b> The statements are MySQL/MariaDB dialect. On any other
 * database (H2 in tests, where Hibernate owns the schema) the runner detects the product
 * and returns after one INFO line.</p>
 */
@Configuration
public class SchemaMigrationConfig {

    private static final Logger log = LoggerFactory.getLogger(SchemaMigrationConfig.class);

    @Bean
    CommandLineRunner ensureSlotSchedulingSchema(JdbcTemplate jdbcTemplate) {
        return args -> {
            // These guards are MySQL-dialect DDL/DML (MODIFY COLUMN, UPDATE..JOIN,
            // ENGINE=InnoDB, ON DUPLICATE KEY UPDATE) for the production schema that
            // runs under ddl-auto=validate. On any other database (H2 in tests, where
            // Hibernate create-drop owns the schema) they can never succeed, so skip
            // them with one INFO instead of a WARN per statement.
            String product = "?";
            try {
                String detected = jdbcTemplate.execute(
                        (ConnectionCallback<String>) conn -> conn.getMetaData().getDatabaseProductName());
                if (detected != null) {
                    product = detected;
                }
            } catch (Exception ex) {
                log.debug("Could not detect database product, running MySQL guards anyway: {}", ex.getMessage());
            }
            String lowerProduct = product.toLowerCase();
            if (!lowerProduct.contains("mysql") && !lowerProduct.contains("mariadb")) {
                log.info("Schema migration guards target MySQL only — skipping on {} "
                        + "(schema is Hibernate-managed here)", product);
                return;
            }
            try {
                // Proctoring tables are now managed by JPA entities – do NOT drop them.

                // Course IDs regressed to negative values while Course used AUTO
                // generation (Hibernate emulated a sequence in `courses_seq`). Align the
                // column with the entity's IDENTITY strategy and remove the emulation
                // table. Idempotent: a correct schema is untouched.
                ensureCourseIdAutoIncrement(jdbcTemplate);

                dropLegacyAssessmentSlotColumns(jdbcTemplate);

                ensureColumn(jdbcTemplate, "assessments", "negative_marking", "DOUBLE NOT NULL DEFAULT 0");
                try {
                    safeExecute(jdbcTemplate, "ALTER TABLE assessments MODIFY COLUMN negative_marking DOUBLE NOT NULL DEFAULT 0");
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
                    safeExecute(jdbcTemplate, "ALTER TABLE assessment_slots MODIFY COLUMN status VARCHAR(255) NOT NULL DEFAULT 'BOOKED'");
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
                    safeExecute(jdbcTemplate,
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
                    safeExecute(jdbcTemplate, "UPDATE users SET role = 'INSTRUCTOR' WHERE role = 'FACULTY'");
                } catch (Exception ex) {
                    log.warn("Could not normalize FACULTY roles: {}", ex.getMessage());
                }

                // (The old assessments.slot_* backfills were removed: the columns themselves
                // are dropped by dropLegacyAssessmentSlotColumns above, so these UPDATEs could
                // never succeed and only printed four WARNs on every boot. Slot scheduling
                // now lives in booking_slots; the assessment_attempts.slot_start_at backfill
                // further down is the remaining historical timeline repair.)

                // Legacy per-student slot backfill. Isolated in its own try/catch: on a
                // schema without assessment_slots this must warn and continue — it must
                // never abort the guards below it (that exact abort once skipped
                // ai_capacity_leases creation in production).
                try {
                    safeExecute(jdbcTemplate, "UPDATE assessment_slots s JOIN assessments a ON s.assessment_id = a.assessment_id " +
                            "SET s.slot_date = DATE(a.scheduled_at) WHERE s.slot_date IS NULL");
                    safeExecute(jdbcTemplate, "UPDATE assessment_slots s JOIN assessments a ON s.assessment_id = a.assessment_id " +
                            "SET s.slot_time = TIME(a.scheduled_at) WHERE s.slot_time IS NULL");
                    safeExecute(jdbcTemplate, "UPDATE assessment_slots SET slot_index = 1 WHERE slot_index IS NULL");
                } catch (Exception ex) {
                    log.warn("Legacy assessment_slots backfill skipped: {}", ex.getMessage());
                }
                safeExecute(jdbcTemplate, "UPDATE assessment_results r " +
                        "JOIN (SELECT r2.result_id, COUNT(*) AS rn FROM assessment_results r2 " +
                        "  JOIN assessment_results r3 ON r3.assessment_id = r2.assessment_id " +
                        "    AND r3.student_id = r2.student_id AND r3.result_id <= r2.result_id " +
                        "  WHERE r2.attempt_number IS NULL GROUP BY r2.result_id) tmp " +
                        "ON r.result_id = tmp.result_id " +
                        "SET r.attempt_number = tmp.rn");
                safeExecute(jdbcTemplate, "UPDATE assessment_results SET attempt_number = 1 WHERE attempt_number IS NULL");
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
                safeExecute(jdbcTemplate, "UPDATE refresh_tokens SET issued_at = NOW() WHERE issued_at IS NULL");
                safeExecute(jdbcTemplate, "UPDATE refresh_tokens SET created_at = issued_at WHERE created_at IS NULL");
                safeExecute(jdbcTemplate, "UPDATE refresh_tokens SET revoked = 0 WHERE revoked IS NULL");
                // Notification prefs
                ensureColumn(jdbcTemplate, "Users", "email_notifications", "TINYINT(1) NOT NULL DEFAULT 1");
                ensureColumn(jdbcTemplate, "Users", "assessment_reminders", "TINYINT(1) NOT NULL DEFAULT 1");
                ensureColumn(jdbcTemplate, "Users", "course_updates", "TINYINT(1) NOT NULL DEFAULT 0");
                // Fix defaults for any existing rows without proper values
                safeExecute(jdbcTemplate, "UPDATE users SET email_notifications = 1 WHERE email_notifications IS NULL OR email_notifications = 0");
                safeExecute(jdbcTemplate, "UPDATE users SET assessment_reminders = 1 WHERE assessment_reminders IS NULL OR assessment_reminders = 0");
                safeExecute(jdbcTemplate, "UPDATE users SET course_updates = 0 WHERE course_updates IS NULL OR course_updates = 1");
                // Bookmarked count on results (result breakdown display)
                ensureColumn(jdbcTemplate, "assessment_results", "bookmarked_count", "INT NULL DEFAULT 0");
                // System settings table
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS system_settings (" +
                    "id INT NOT NULL AUTO_INCREMENT, " +
                    "enable_self_registration TINYINT(1) NOT NULL DEFAULT 1, " +
                    "enable_google_auth TINYINT(1) NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY (id)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");

                // Server-persisted lesson progress (V029). The course player used to
                // keep completion state in localStorage only; this table is the source
                // of truth so progress follows the student across devices.
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS lesson_progress (" +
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
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS ai_capacity_leases (" +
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
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS assessment_attempts (" +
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
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS time_extensions (" +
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
                    safeExecute(jdbcTemplate, "ALTER TABLE assessment_submissions DROP INDEX uq_assessment_submissions_question");
                } catch (Exception ex) {
                    log.warn("Could not drop legacy uq_assessment_submissions_question: {}", ex.getMessage());
                }
                ensureUniqueIndex(jdbcTemplate, "assessment_submissions",
                        "uq_assessment_submissions_attempt_question", "assessment_id, question_id, student_id, attempt_id");

                // Backfill one COMPLETED attempt row per existing result (idempotent),
                // then attach historical submissions/results/sessions to their attempt.
                safeExecute(jdbcTemplate, "INSERT INTO assessment_attempts " +
                    "(assessment_id, student_id, attempt_number, status, result_id, completed_at, submitted_at, evaluated_at, booked_at) " +
                    "SELECT r.assessment_id, r.student_id, r.attempt_number, 'COMPLETED', r.result_id, r.completed_at, r.completed_at, r.completed_at, r.completed_at " +
                    "FROM assessment_results r WHERE NOT EXISTS (SELECT 1 FROM assessment_attempts a " +
                    "WHERE a.assessment_id = r.assessment_id AND a.student_id = r.student_id AND a.attempt_number = r.attempt_number)");
                safeExecute(jdbcTemplate, "UPDATE assessment_submissions s JOIN (" +
                    "SELECT s2.submission_id, MAX(a.attempt_id) AS attempt_id FROM assessment_submissions s2 " +
                    "JOIN assessment_results r ON r.assessment_id = s2.assessment_id AND r.student_id = s2.student_id " +
                    "JOIN assessment_attempts a ON a.assessment_id = r.assessment_id AND a.student_id = r.student_id AND a.attempt_number = r.attempt_number " +
                    "GROUP BY s2.submission_id) x ON x.submission_id = s.submission_id SET s.attempt_id = x.attempt_id");
                safeExecute(jdbcTemplate, "UPDATE assessment_results r " +
                    "JOIN assessment_attempts a ON a.assessment_id = r.assessment_id AND a.student_id = r.student_id AND a.attempt_number = r.attempt_number " +
                    "SET r.attempt_id = a.attempt_id");
                safeExecute(jdbcTemplate, "UPDATE proctoring_sessions ps JOIN (" +
                    "SELECT ps2.session_id, MAX(a.attempt_id) AS attempt_id FROM proctoring_sessions ps2 " +
                    "JOIN assessment_results r ON r.assessment_id = ps2.assessment_id AND r.student_id = ps2.student_id " +
                    "JOIN assessment_attempts a ON a.assessment_id = r.assessment_id AND a.student_id = r.student_id AND a.attempt_number = r.attempt_number " +
                    "GROUP BY ps2.session_id) x ON x.session_id = ps.session_id SET ps.attempt_id = x.attempt_id");

                // The settings seed lives further down, after every NOT NULL settings
                // column is guaranteed to exist: a partial INSERT here failed on schemas
                // where booking_slot_cleanup_hours / proctoring_* are NOT NULL without a
                // default (Hibernate-managed tables), producing a WARN on every boot.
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
                    safeExecute(jdbcTemplate, "UPDATE assessment_attempts a " +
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
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS course_levels (" +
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
                // Legacy deployments may retain this retired column without a
                // default, which breaks inserts because CourseLevel no longer
                // maps it.
                if (columnExists(jdbcTemplate, "course_levels", "requires_approval")) {
                    safeExecute(jdbcTemplate,
                        "ALTER TABLE course_levels MODIFY COLUMN requires_approval TINYINT(1) NOT NULL DEFAULT 0");
                }

                // Keep legacy databases compatible with the expanded assessment
                // lifecycle enum used by the current entity and seeders.
                safeExecute(jdbcTemplate,
                    "ALTER TABLE assessments MODIFY COLUMN status " +
                    "ENUM('DRAFT','VALIDATED','PUBLISHED','SCHEDULED','OPEN','CLOSED'," +
                    "'ARCHIVED','IN_PROGRESS','COMPLETED','CANCELLED') NOT NULL DEFAULT 'SCHEDULED'");

                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS level_progress (" +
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
                safeExecute(jdbcTemplate, "DROP TABLE IF EXISTS reattempt_requests");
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
                try { safeExecute(jdbcTemplate, "ALTER TABLE modules ADD CONSTRAINT fk_modules_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL"); } catch (Exception ex) { log.debug("FK modules.level_id already exists"); }
                try { safeExecute(jdbcTemplate, "ALTER TABLE quizzes ADD CONSTRAINT fk_quizzes_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL"); } catch (Exception ex) { log.debug("FK quizzes.level_id already exists"); }
                try { safeExecute(jdbcTemplate, "ALTER TABLE assessments ADD CONSTRAINT fk_assessments_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL"); } catch (Exception ex) { log.debug("FK assessments.level_id already exists"); }
                try { safeExecute(jdbcTemplate, "ALTER TABLE quizattempts ADD CONSTRAINT fk_qa_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL"); } catch (Exception ex) { log.debug("FK quizattempts.level_id already exists"); }
                try { safeExecute(jdbcTemplate, "ALTER TABLE quizattempts ADD CONSTRAINT fk_qa_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE SET NULL"); } catch (Exception ex) { log.debug("FK quizattempts.course_id already exists"); }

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
                safeUpdate(jdbcTemplate, "UPDATE level_progress SET progress_status = 'CLEARED', updated_at = COALESCE(updated_at, NOW()) WHERE level_status = 'COMPLETED' AND progress_status = 'NOT_CLEARED'");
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
                    safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS booking_slots (" +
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
                    safeUpdate(jdbcTemplate, "UPDATE booking_slots SET opens_at = start_datetime WHERE opens_at IS NULL");
                    try {
                        safeExecute(jdbcTemplate, "ALTER TABLE booking_slots MODIFY COLUMN opens_at DATETIME NOT NULL");
                    } catch (Exception ex) {
                        log.warn("Could not set NOT NULL on booking_slots.opens_at: {}", ex.getMessage());
                    }
                    // Availability queries filter (status, opens_at) against :now on every
                    // student slot listing — index keeps that off a table scan.
                    ensureIndex(jdbcTemplate, "booking_slots", "idx_bs_status_opens", "status, opens_at");

                    // V094: Instructor assignment to booking slots
                    ensureColumn(jdbcTemplate, "booking_slots", "instructor_id", "INT NULL");
                    try {
                        safeExecute(jdbcTemplate, "ALTER TABLE booking_slots ADD CONSTRAINT fk_booking_slot_instructor FOREIGN KEY (instructor_id) REFERENCES users(user_id) ON DELETE SET NULL");
                    } catch (Exception ex) {
                        log.debug("FK fk_booking_slot_instructor already exists: {}", ex.getMessage());
                    }
                    ensureIndex(jdbcTemplate, "booking_slots", "idx_bs_instructor", "instructor_id");
                } catch (Exception ex) {
                    log.warn("Could not ensure booking_slots Open At schema: {}", ex.getMessage());
                }

                // V081: assessment_attempts.booking_id must clear itself when the transient
                // booking row is deleted (retention sweep / cascades). V045 asked for
                // ON DELETE SET NULL, but a Hibernate-generated constraint carries
                // NO ACTION, so every booking-delete site would otherwise have to null the
                // pointer by hand. SET NULL is strictly weaker, so applying it cannot break
                // a delete that previously succeeded.
                ensureAttemptBookingFkSetNull(jdbcTemplate);

                // V088: in-app notification inbox (STU-A09). The table is additive, so a
                // guard here keeps a fresh DB startable without a manual migration.
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS notifications (" +
                    "notification_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "user_id INT NOT NULL, " +
                    "type VARCHAR(40) NOT NULL, " +
                    "title VARCHAR(200) NOT NULL, " +
                    "message VARCHAR(1000) NOT NULL, " +
                    "link VARCHAR(500) NULL, " +
                    "read_at DATETIME NULL, " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "PRIMARY KEY (notification_id), " +
                    "KEY idx_notifications_user (user_id), " +
                    "KEY idx_notifications_unread (user_id, read_at), " +
                    "CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                // V089: server-side practice sessions (STU-A10). Additive table, so the guard
                // keeps a fresh DB startable without applying the migration by hand.
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS practice_sessions (" +
                    "session_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "user_id INT NOT NULL, " +
                    "status VARCHAR(16) NOT NULL, " +
                    "started_at DATETIME NOT NULL, " +
                    "last_activity_at DATETIME NULL, " +
                    "ended_at DATETIME NULL, " +
                    "end_reason VARCHAR(40) NULL, " +
                    "PRIMARY KEY (session_id), " +
                    "KEY idx_practice_sessions_user_status (user_id, status), " +
                    "KEY idx_practice_sessions_started (started_at), " +
                    "CONSTRAINT fk_practice_sessions_user FOREIGN KEY (user_id) REFERENCES users (user_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                // V090: category-wise passing criteria + immutable grading snapshots.
                // Configuration table only — the thresholds a student was actually graded
                // against are frozen into assessment_results.grading_snapshot_json, so a later
                // edit or delete here can never rewrite a finalized result.
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS assessment_category_criteria (" +
                    "criteria_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "assessment_id BIGINT NOT NULL, " +
                    "category_id BIGINT NOT NULL, " +
                    "passing_percentage DOUBLE NOT NULL, " +
                    "required BIT(1) NOT NULL DEFAULT b'1', " +
                    "created_at DATETIME(6) NULL, " +
                    "updated_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (criteria_id), " +
                    "UNIQUE KEY uq_category_criteria_assessment_category (assessment_id, category_id), " +
                    "KEY idx_category_criteria_category (category_id), " +
                    "CONSTRAINT fk_category_criteria_assessment FOREIGN KEY (assessment_id) REFERENCES assessments (assessment_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_category_criteria_category FOREIGN KEY (category_id) REFERENCES assessment_categories (category_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                // LONGTEXT (not JSON) so the column also works on MySQL 5.7; the application owns
                // the shape and validates the format version on read. Existing rows stay NULL
                // and are read with the live derivation — never backfilled with a guess.
                ensureColumn(jdbcTemplate, "assessment_results", "grading_snapshot_json", "LONGTEXT NULL");
                ensureColumn(jdbcTemplate, "assessment_results", "snapshot_version", "INT NULL");

                // V091: Clean up any zero dates in assessment_attendance and ensure DEFAULT CURRENT_TIMESTAMP(6)
                safeExecute(jdbcTemplate, "UPDATE assessment_attendance SET created_at = NOW(6) WHERE CAST(created_at AS CHAR) LIKE '0000-00-00%' OR created_at IS NULL");
                safeExecute(jdbcTemplate, "UPDATE assessment_attendance SET updated_at = NOW(6) WHERE CAST(updated_at AS CHAR) LIKE '0000-00-00%' OR updated_at IS NULL");
                safeExecute(jdbcTemplate, "ALTER TABLE assessment_attendance MODIFY COLUMN created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)");
                safeExecute(jdbcTemplate, "ALTER TABLE assessment_attendance MODIFY COLUMN updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)");

                // V095: OBE foundation (additive). Tables back Program Outcomes, CLOs,
                // Bloom taxonomy, course topics, learning objectives, and their mappings.
                // Existing assessment/question/result rows are never modified. The guard is
                // idempotent so a fresh DB can boot with ddl-auto=validate before migrations.
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS program_outcomes (" +
                    "po_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "code VARCHAR(50) NOT NULL, " +
                    "title VARCHAR(255) NOT NULL, " +
                    "description TEXT NULL, " +
                    "active BIT(1) NOT NULL DEFAULT b'1', " +
                    "created_at DATETIME(6) NULL, " +
                    "updated_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (po_id), " +
                    "UNIQUE KEY uq_program_outcomes_code (code)" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS bloom_levels (" +
                    "bloom_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "level_order INT NOT NULL, " +
                    "code VARCHAR(50) NOT NULL, " +
                    "name VARCHAR(100) NOT NULL, " +
                    "description TEXT NULL, " +
                    "active BIT(1) NOT NULL DEFAULT b'1', " +
                    "created_at DATETIME(6) NULL, " +
                    "updated_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (bloom_id), " +
                    "UNIQUE KEY uq_bloom_levels_code (code), " +
                    "UNIQUE KEY uq_bloom_levels_order (level_order)" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS course_topics (" +
                    "topic_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "course_id INT NOT NULL, " +
                    "level_id BIGINT NULL, " +
                    "name VARCHAR(255) NOT NULL, " +
                    "description TEXT NULL, " +
                    "display_order INT NOT NULL DEFAULT 0, " +
                    "active BIT(1) NOT NULL DEFAULT b'1', " +
                    "created_at DATETIME(6) NULL, " +
                    "updated_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (topic_id), " +
                    "KEY idx_course_topics_course (course_id), " +
                    "KEY idx_course_topics_level (level_id), " +
                    "CONSTRAINT fk_course_topics_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_course_topics_level FOREIGN KEY (level_id) REFERENCES course_levels (level_id) ON DELETE SET NULL" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS course_learning_outcomes (" +
                    "clo_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "course_id INT NOT NULL, " +
                    "code VARCHAR(50) NOT NULL, " +
                    "title VARCHAR(255) NOT NULL, " +
                    "description TEXT NULL, " +
                    "active BIT(1) NOT NULL DEFAULT b'1', " +
                    "created_at DATETIME(6) NULL, " +
                    "updated_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (clo_id), " +
                    "UNIQUE KEY uq_course_clo_code (course_id, code), " +
                    "KEY idx_course_clos_course (course_id), " +
                    "CONSTRAINT fk_course_clos_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS clo_po_mappings (" +
                    "mapping_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "clo_id BIGINT NOT NULL, " +
                    "po_id BIGINT NOT NULL, " +
                    "weight DECIMAL(5,2) NULL, " +
                    "created_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (mapping_id), " +
                    "UNIQUE KEY uq_clo_po_mapping (clo_id, po_id), " +
                    "KEY idx_clo_po_po (po_id), " +
                    "CONSTRAINT fk_clo_po_clo FOREIGN KEY (clo_id) REFERENCES course_learning_outcomes (clo_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_clo_po_po FOREIGN KEY (po_id) REFERENCES program_outcomes (po_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS learning_objectives (" +
                    "objective_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "course_id INT NOT NULL, " +
                    "topic_id BIGINT NULL, " +
                    "bloom_id BIGINT NULL, " +
                    "code VARCHAR(50) NULL, " +
                    "title VARCHAR(255) NOT NULL, " +
                    "description TEXT NULL, " +
                    "active BIT(1) NOT NULL DEFAULT b'1', " +
                    "created_at DATETIME(6) NULL, " +
                    "updated_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (objective_id), " +
                    "KEY idx_learning_objectives_course (course_id), " +
                    "KEY idx_learning_objectives_topic (topic_id), " +
                    "KEY idx_learning_objectives_bloom (bloom_id), " +
                    "CONSTRAINT fk_learning_objectives_course FOREIGN KEY (course_id) REFERENCES courses (course_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_learning_objectives_topic FOREIGN KEY (topic_id) REFERENCES course_topics (topic_id) ON DELETE SET NULL, " +
                    "CONSTRAINT fk_learning_objectives_bloom FOREIGN KEY (bloom_id) REFERENCES bloom_levels (bloom_id) ON DELETE SET NULL" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS learning_objective_clo_mappings (" +
                    "mapping_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "objective_id BIGINT NOT NULL, " +
                    "clo_id BIGINT NOT NULL, " +
                    "created_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (mapping_id), " +
                    "UNIQUE KEY uq_objective_clo_mapping (objective_id, clo_id), " +
                    "KEY idx_objective_clo_clo (clo_id), " +
                    "CONSTRAINT fk_objective_clo_objective FOREIGN KEY (objective_id) REFERENCES learning_objectives (objective_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_objective_clo_clo FOREIGN KEY (clo_id) REFERENCES course_learning_outcomes (clo_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                // Seed Bloom's Revised Taxonomy. INSERT IGNORE preserves any admin edits.
                safeExecute(jdbcTemplate, "INSERT IGNORE INTO bloom_levels (level_order, code, name, description, active, created_at, updated_at) VALUES " +
                    "(1, 'REMEMBER', 'Remember', 'Recall facts and basic concepts.', b'1', NOW(6), NOW(6)), " +
                    "(2, 'UNDERSTAND', 'Understand', 'Explain ideas or concepts.', b'1', NOW(6), NOW(6)), " +
                    "(3, 'APPLY', 'Apply', 'Use information in new situations.', b'1', NOW(6), NOW(6)), " +
                    "(4, 'ANALYZE', 'Analyze', 'Draw connections among ideas.', b'1', NOW(6), NOW(6)), " +
                    "(5, 'EVALUATE', 'Evaluate', 'Justify a stand or decision.', b'1', NOW(6), NOW(6)), " +
                    "(6, 'CREATE', 'Create', 'Produce new or original work.', b'1', NOW(6), NOW(6))");

                // V096: OBE question tagging, assessment blueprint, and immutable OBE snapshot.
                // Additive only — a paper without tags or an ACTIVE blueprint keeps the exact
                // legacy behaviour. Idempotent so a fresh DB can boot with ddl-auto=validate.
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS question_learning_objectives (" +
                    "mapping_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "question_id BIGINT NOT NULL, " +
                    "objective_id BIGINT NOT NULL, " +
                    "created_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (mapping_id), " +
                    "UNIQUE KEY uq_question_objective (question_id, objective_id), " +
                    "KEY idx_question_objectives_objective (objective_id), " +
                    "CONSTRAINT fk_question_objective_question FOREIGN KEY (question_id) REFERENCES assessment_questions (question_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_question_objective_objective FOREIGN KEY (objective_id) REFERENCES learning_objectives (objective_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS assessment_blueprints (" +
                    "blueprint_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "assessment_id BIGINT NOT NULL, " +
                    "version INT NOT NULL, " +
                    "status VARCHAR(20) NOT NULL DEFAULT 'DRAFT', " +
                    "notes TEXT NULL, " +
                    "created_by INT NULL, " +
                    "created_at DATETIME(6) NULL, " +
                    "updated_at DATETIME(6) NULL, " +
                    "activated_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (blueprint_id), " +
                    "UNIQUE KEY uq_blueprint_assessment_version (assessment_id, version), " +
                    "KEY idx_blueprints_assessment_status (assessment_id, status), " +
                    "CONSTRAINT fk_blueprint_assessment FOREIGN KEY (assessment_id) REFERENCES assessments (assessment_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_blueprint_created_by FOREIGN KEY (created_by) REFERENCES users (user_id) ON DELETE SET NULL" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS assessment_blueprint_rows (" +
                    "row_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "blueprint_id BIGINT NOT NULL, " +
                    "dimension VARCHAR(20) NOT NULL, " +
                    "ref_id BIGINT NULL, " +
                    "ref_key VARCHAR(120) NOT NULL, " +
                    "label VARCHAR(255) NULL, " +
                    "target_count INT NULL, " +
                    "target_percentage DECIMAL(5,2) NULL, " +
                    "min_count INT NULL, " +
                    "max_count INT NULL, " +
                    "display_order INT NOT NULL DEFAULT 0, " +
                    "created_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (row_id), " +
                    "UNIQUE KEY uq_blueprint_row_dimension (blueprint_id, dimension, ref_key), " +
                    "KEY idx_blueprint_rows_blueprint (blueprint_id), " +
                    "CONSTRAINT fk_blueprint_row_blueprint FOREIGN KEY (blueprint_id) REFERENCES assessment_blueprints (blueprint_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS assessment_obe_snapshots (" +
                    "snapshot_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "assessment_id BIGINT NOT NULL, " +
                    "attempt_id BIGINT NULL, " +
                    "result_id BIGINT NULL, " +
                    "blueprint_id BIGINT NULL, " +
                    "snapshot_version INT NOT NULL DEFAULT 1, " +
                    "obe_json LONGTEXT NOT NULL, " +
                    "captured_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (snapshot_id), " +
                    "UNIQUE KEY uq_obe_snapshot_attempt (attempt_id), " +
                    "KEY idx_obe_snapshots_assessment (assessment_id), " +
                    "KEY idx_obe_snapshots_result (result_id), " +
                    "CONSTRAINT fk_obe_snapshot_assessment FOREIGN KEY (assessment_id) REFERENCES assessments (assessment_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_obe_snapshot_attempt FOREIGN KEY (attempt_id) REFERENCES assessment_attempts (attempt_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_obe_snapshot_result FOREIGN KEY (result_id) REFERENCES assessment_results (result_id) ON DELETE SET NULL, " +
                    "CONSTRAINT fk_obe_snapshot_blueprint FOREIGN KEY (blueprint_id) REFERENCES assessment_blueprints (blueprint_id) ON DELETE SET NULL" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                // V099: Blueprint marks target & multi-form/option-seed tracking on attempts.
                ensureColumn(jdbcTemplate, "assessment_blueprint_rows", "target_marks", "DOUBLE NULL");
                ensureColumn(jdbcTemplate, "assessment_attempts", "form_code", "VARCHAR(20) NULL");
                ensureColumn(jdbcTemplate, "assessment_attempts", "option_seed", "BIGINT NULL");

                // V100: State transitions, rubric scores, and result correction audits.
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS assessment_state_transitions (" +
                    "transition_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "entity_type VARCHAR(30) NOT NULL, " +
                    "entity_id BIGINT NOT NULL, " +
                    "from_status VARCHAR(40) NULL, " +
                    "to_status VARCHAR(40) NOT NULL, " +
                    "actor_id INT NULL, " +
                    "reason TEXT NULL, " +
                    "created_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (transition_id), " +
                    "KEY idx_ast_entity (entity_type, entity_id)" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS evaluation_rubric_scores (" +
                    "rubric_score_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "attempt_id BIGINT NOT NULL, " +
                    "question_id BIGINT NOT NULL, " +
                    "awarded_marks DOUBLE NOT NULL, " +
                    "max_marks DOUBLE NOT NULL, " +
                    "feedback TEXT NULL, " +
                    "criteria_breakdown_json LONGTEXT NULL, " +
                    "graded_by INT NULL, " +
                    "graded_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (rubric_score_id), " +
                    "UNIQUE KEY uq_rubric_attempt_question (attempt_id, question_id), " +
                    "KEY idx_rubric_attempt (attempt_id)" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS result_correction_audits (" +
                    "correction_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "result_id BIGINT NOT NULL, " +
                    "actor_id INT NULL, " +
                    "reason TEXT NOT NULL, " +
                    "previous_value VARCHAR(255) NOT NULL, " +
                    "updated_value VARCHAR(255) NOT NULL, " +
                    "created_at DATETIME(6) NULL, " +
                    "PRIMARY KEY (correction_id), " +
                    "KEY idx_rca_result (result_id)" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS student_level_status_history (" +                    "history_id BIGINT NOT NULL AUTO_INCREMENT, " +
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
                safeUpdate(jdbcTemplate, "UPDATE courses SET thumbnail = '/courses/backend-architecture.svg' WHERE title LIKE '%Backend Architecture%'");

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
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS quiz_attempt_questions (" +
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
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS venues (" +
                    "venue_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "name VARCHAR(100) NOT NULL, " +
                    "physical_capacity INT NOT NULL, " +
                    "priority INT NOT NULL DEFAULT 0, " +
                    "enabled BOOLEAN NOT NULL DEFAULT TRUE, " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "updated_at DATETIME NULL, " +
                    "PRIMARY KEY (venue_id)" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS venue_allocations (" +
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

                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS allocation_eligibilities (" +
                    "eligibility_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    "allocation_id BIGINT NOT NULL, " +
                    "course_id INT NULL, " +
                    "level_id BIGINT NULL, " +
                    "assessment_id BIGINT NULL, " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "PRIMARY KEY (eligibility_id), " +
                    "CONSTRAINT fk_ae_allocation FOREIGN KEY (allocation_id) REFERENCES venue_allocations(allocation_id) ON DELETE CASCADE" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS allocation_schedules (" +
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
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS student_bookings (" +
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
                safeExecute(jdbcTemplate, "CREATE TABLE IF NOT EXISTS assessment_sections (" +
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
                // Older section rows may contain MySQL's legacy zero datetime. The
                // JDBC driver rejects those values while hydrating a section proxy,
                // which makes unrelated monitoring/booking reads fail with HTTP 500.
                safeExecute(jdbcTemplate,
                    "UPDATE assessment_sections s " +
                    "LEFT JOIN assessments a ON a.assessment_id = s.assessment_id " +
                    "SET s.created_at = COALESCE(a.created_at, CURRENT_TIMESTAMP) " +
                    "WHERE YEAR(s.created_at) = 0");

                // Add section_id FK to assessment_questions (nullable for backward compat)
                ensureColumn(jdbcTemplate, "assessment_questions", "section_id", "BIGINT NULL");
                ensureIndex(jdbcTemplate, "assessment_questions", "idx_aq_section", "section_id");
                try { safeExecute(jdbcTemplate, "ALTER TABLE assessment_questions ADD CONSTRAINT fk_aq_section FOREIGN KEY (section_id) REFERENCES assessment_sections(section_id) ON DELETE SET NULL"); } catch (Exception ex) { log.debug("FK assessment_questions.section_id already exists"); }

                // V070: per-section attempt clock that enforces time_limit_minutes.
                // Own try/catch: the block above is one big try that swallows sibling
                // failures, so a failure here must not be reported as the section work
                // having succeeded.
                try {
                    safeExecute(jdbcTemplate,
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
                safeExecute(jdbcTemplate, "INSERT IGNORE INTO assessment_sections (assessment_id, title, display_order, category_id, type_id, navigation_mode, enabled) " +
                    "SELECT a.assessment_id, a.title, 1, a.category_id, a.type_id, 'FREE', TRUE " +
                    "FROM assessments a " +
                    "WHERE EXISTS (SELECT 1 FROM assessment_questions q WHERE q.assessment_id = a.assessment_id) " +
                    "AND NOT EXISTS (SELECT 1 FROM assessment_sections s WHERE s.assessment_id = a.assessment_id)");

                // Migrate existing questions to the default section
                safeExecute(jdbcTemplate, "UPDATE assessment_questions q " +
                    "JOIN assessment_sections s ON s.assessment_id = q.assessment_id AND s.display_order = 1 " +
                    "SET q.section_id = s.section_id " +
                    "WHERE q.section_id IS NULL");

                // Code Review feature tables
                try {
                    safeExecute(jdbcTemplate,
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
                    safeExecute(jdbcTemplate,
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
                    safeExecute(jdbcTemplate,
                        "UPDATE courses c " +
                        "JOIN users u ON c.instructor_id = u.user_id " +
                        "SET c.instructor_id = (SELECT user_id FROM (SELECT user_id FROM users WHERE role = 'INSTRUCTOR' ORDER BY user_id ASC LIMIT 1) AS tmp_inst) " +
                        "WHERE u.role = 'ADMIN'");

                    safeExecute(jdbcTemplate,
                        "UPDATE assessments a " +
                        "JOIN users u ON a.instructor_id = u.user_id " +
                        "SET a.instructor_id = (SELECT user_id FROM (SELECT user_id FROM users WHERE role = 'INSTRUCTOR' ORDER BY user_id ASC LIMIT 1) AS tmp_inst) " +
                        "WHERE u.role = 'ADMIN'");

                    safeExecute(jdbcTemplate,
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

            // V086: soft delete for the platform-global practice library. Own try/catch so
            // a failure here cannot be masked by (or mask) any block above. Without the
            // column the entity mapping fails validation on a fresh DB.
            try {
                ensureColumn(jdbcTemplate, "practice_problems", "archived", "BIT(1) NOT NULL DEFAULT 0");
                try {
                    safeExecute(jdbcTemplate,
                            "CREATE INDEX idx_practice_problem_archived ON practice_problems (archived, is_published)");
                } catch (Exception ex) {
                    if (!isAlreadyApplied(ex)) {
                        log.warn("Could not create idx_practice_problem_archived: {}", ex.getMessage());
                    }
                }
            } catch (Exception ex) {
                log.warn("practice_problems archive guard skipped: {}", ex.getMessage());
            }

            // V087: default-section backfill, moved off the read path (INS-12).
            //
            // The multi-section invariant is "every assessment has at least one section",
            // and GET /api/assessments/{id}/sections used to establish it by inserting the
            // default section when it found none — so a read performed a write, could not
            // run read-only, and left no audit trail. The invariant is now created on the
            // write path; this backfills the assessments that predate it.
            //
            // Own try/catch, and NOT gated on "has questions" like the older guard inside
            // the enclosed block above: that one is only reached when every earlier statement
            // in that big try succeeds, which is exactly how this database ended up with 123
            // assessments and zero sections.
            try {
                int created = jdbcTemplate.update(
                        "INSERT INTO assessment_sections "
                        + "(assessment_id, title, display_order, category_id, type_id, navigation_mode, enabled, created_at) "
                        + "SELECT a.assessment_id, LEFT(COALESCE(NULLIF(TRIM(a.title), ''), 'Assessment'), 200), "
                        + "1, a.category_id, a.type_id, 'FREE', TRUE, NOW() "
                        + "FROM assessments a "
                        + "WHERE NOT EXISTS (SELECT 1 FROM assessment_sections s "
                        + "WHERE s.assessment_id = a.assessment_id)");
                if (created > 0) {
                    log.info("Backfilled {} default assessment section(s)", created);
                }
            } catch (Exception ex) {
                log.warn("assessment_sections default backfill skipped: {}", ex.getMessage());
            }

            // V080: Instructor-marked assessment attendance. Own try/catch so a failure
            // here cannot be masked by (or mask) any block above — the assessment_sections
            // block above shares the enclosing try, and the code-review block swallows
            // sibling failures, which is exactly how a missing attendance table would go
            // unnoticed until a student's exam launch started failing.
            try {
                jdbcTemplate.execute(
                    "CREATE TABLE IF NOT EXISTS assessment_attendance (" +
                    "attendance_id BIGINT NOT NULL AUTO_INCREMENT, " +
                    // V074: nullable, with ON DELETE SET NULL below — attendance is a
                    // HISTORY of a transient booking and must outlive it.
                    "booking_id BIGINT NULL, " +
                    "assessment_id BIGINT NOT NULL, " +
                    "slot_id BIGINT NULL, " +
                    "student_id INT NOT NULL, " +
                    "status VARCHAR(20) NOT NULL DEFAULT 'ABSENT', " +
                    "marked_by INT NULL, " +
                    "marked_at DATETIME NULL, " +
                    "created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP, " +
                    "updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP, " +
                    "PRIMARY KEY (attendance_id), " +
                    "UNIQUE KEY uq_attendance_booking (booking_id), " +
                    "KEY idx_attendance_assessment (assessment_id, status), " +
                    "KEY idx_attendance_student (student_id, assessment_id), " +
                    "CONSTRAINT fk_attendance_booking FOREIGN KEY (booking_id) REFERENCES student_bookings(booking_id) ON DELETE SET NULL, " +
                    "CONSTRAINT fk_attendance_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(assessment_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_attendance_student FOREIGN KEY (student_id) REFERENCES users(user_id) ON DELETE CASCADE, " +
                    "CONSTRAINT fk_attendance_marker FOREIGN KEY (marked_by) REFERENCES users(user_id) ON DELETE SET NULL" +
                    ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");

                // Backfill existing ACTIVE bookings as ABSENT. Defaulting to ABSENT is the
                // fail-closed direction: switching the feature on mid-cycle must not hand
                // an unmarked student an exam they were never rolled-called for. INSERT
                // IGNORE keeps this idempotent across restarts.
                jdbcTemplate.execute(
                    "INSERT IGNORE INTO assessment_attendance (booking_id, assessment_id, slot_id, student_id, status) " +
                    "SELECT b.booking_id, b.assessment_id, b.slot_id, b.student_id, 'ABSENT' " +
                    "FROM student_bookings b " +
                    "WHERE b.status IN ('BOOKED', 'CONFIRMED', 'CHECKED_IN', 'IN_PROGRESS')");

                // V074: align the two transient-parent FKs to ON DELETE SET NULL. Runs after
                // the CREATE TABLE above so a schema born in this same startup is aligned too.
                ensureAttendanceFkSetNull(jdbcTemplate, "booking_id");
                ensureAttendanceFkSetNull(jdbcTemplate, "slot_id");
            } catch (Exception ex) {
                log.warn("assessment_attendance guard skipped: {}", ex.getMessage());
            }

            // V075: proctoring violation evidence retention. MUST be its own try/catch
            // AFTER the big guard above (which aborts at the legacy assessment_slots
            // UPDATE on this database) — otherwise these columns are never created and
            // ddl-auto=validate rejects the context before any later guard runs.
            //
            // Two lifetimes, one row: the EVENT (type, severity, timestamp) is an audit
            // fact the permanent report keeps counting forever; the EVIDENCE (screenshot
            // + details payload, ~38 KB avg) is a bulky artifact an admin can shorten.
            // EvidenceRetentionService's 03:00 sweep phases them separately:
            //   evidenceRetentionDays -> strip screenshot_data/details, keep the row
            //   logRetentionDays      -> delete the row itself
            // 0/negative disables a phase. Defaults are 90/90 = the pre-V075 behaviour.
            try {
                ensureColumn(jdbcTemplate, "proctoring_sessions", "violation_low_count", "INT NOT NULL DEFAULT 0");
                ensureColumn(jdbcTemplate, "proctoring_sessions", "violation_medium_count", "INT NOT NULL DEFAULT 0");
                ensureColumn(jdbcTemplate, "proctoring_sessions", "violation_high_count", "INT NOT NULL DEFAULT 0");
                ensureColumn(jdbcTemplate, "proctoring_sessions", "violation_critical_count", "INT NOT NULL DEFAULT 0");
                ensureColumn(jdbcTemplate, "proctoring_sessions", "fullscreen_exit_count", "INT NULL");
                ensureColumn(jdbcTemplate, "proctoring_sessions", "termination_reason_final", "VARCHAR(64) NULL");
                ensureColumn(jdbcTemplate, "proctoring_sessions", "terminated_at", "DATETIME NULL");
                ensureColumn(jdbcTemplate, "proctoring_sessions", "threshold_reached", "TINYINT(1) NOT NULL DEFAULT 0");
                ensureColumn(jdbcTemplate, "proctoring_sessions", "evidence_purged_at", "DATETIME NULL");
                ensureColumn(jdbcTemplate, "proctoring_sessions", "hold_until", "DATETIME NULL");
                ensureColumn(jdbcTemplate, "proctoring_violations", "evidence_stripped_at", "DATETIME NULL");

                ensureColumn(jdbcTemplate, "system_settings", "proctoring_evidence_retention_days", "INT NOT NULL DEFAULT 90");
                ensureColumn(jdbcTemplate, "system_settings", "proctoring_log_retention_days", "INT NOT NULL DEFAULT 90");
                ensureColumn(jdbcTemplate, "system_settings", "proctoring_evidence_cleanup_enabled", "TINYINT(1) NOT NULL DEFAULT 1");
                ensureColumn(jdbcTemplate, "system_settings", "proctoring_evidence_cleanup_dry_run", "TINYINT(1) NOT NULL DEFAULT 0");
                ensureColumn(jdbcTemplate, "system_settings", "proctoring_evidence_cleanup_batch", "INT NOT NULL DEFAULT 500");

                // Row id=1 has always existed (enable_self_registration); this is only a
                // safety net for a schema rebuilt without the seed.
                // Every column is named explicitly: a fresh H2/MySQL schema that created the
                // table without defaults would otherwise insert NULL into the NOT NULL
                // batch column and the whole guard block would abort.
                safeExecute(jdbcTemplate,
                    "INSERT INTO system_settings (id, enable_google_auth, enable_self_registration, "
                    + "booking_slot_cleanup_hours, proctoring_evidence_retention_days, proctoring_log_retention_days, "
                    + "proctoring_evidence_cleanup_enabled, proctoring_evidence_cleanup_dry_run, proctoring_evidence_cleanup_batch) "
                    + "VALUES (1, 0, 1, 24, 90, 90, 1, 0, 500) ON DUPLICATE KEY UPDATE id = id");

                // Indexes the sweep actually scans on: the delete phase filters
                // (evidence_stripped_at, detected_at), the strip phase filters detected_at.
                ensureIndex(jdbcTemplate, "proctoring_violations", "idx_violation_detected", "detected_at");
                if (!indexExists(jdbcTemplate, "proctoring_violations", "idx_violation_cleanup")) {
                    try {
                        jdbcTemplate.execute("CREATE INDEX idx_violation_cleanup ON proctoring_violations (evidence_stripped_at, detected_at)");
                        log.info("Added index proctoring_violations.idx_violation_cleanup on (evidence_stripped_at, detected_at)");
                    } catch (Exception ex) {
                        log.warn("Could not add index idx_violation_cleanup: {}", ex.getMessage());
                    }
                }

                // Idempotent catch-up for a database that never ran sql/migrations/V075:
                // derive the durable per-severity counters from the rows still present,
                // but ONLY for sessions whose counters are still all-zero (a session the
                // application maintains has a non-zero counter; a purged session has no
                // rows left to join), so a re-run can never lower a maintained counter.
                // NOTE the join key: proctoring_violations.session_id is the BIGINT FK to
                // proctoring_sessions.ID, not the varchar session_id business key.
                jdbcTemplate.execute(
                    "UPDATE proctoring_sessions s "
                    + "LEFT JOIN ("
                    + "  SELECT session_id,"
                    + "         COALESCE(SUM(UPPER(severity) = 'LOW'), 0) AS c_low,"
                    + "         COALESCE(SUM(UPPER(severity) = 'MEDIUM'), 0) AS c_medium,"
                    + "         COALESCE(SUM(UPPER(severity) = 'HIGH'), 0) AS c_high,"
                    + "         COALESCE(SUM(UPPER(severity) = 'CRITICAL'), 0) AS c_critical,"
                    + "         COALESCE(SUM(UPPER(violation_type) IN ('FULLSCREEN_EXIT_DETECTED', 'FULLSCREEN_EXIT')), 0) AS c_fullscreen"
                    + "  FROM proctoring_violations GROUP BY session_id"
                    + ") v ON v.session_id = s.id "
                    + "SET s.violation_low_count = COALESCE(v.c_low, 0), "
                    + "    s.violation_medium_count = COALESCE(v.c_medium, 0), "
                    + "    s.violation_high_count = COALESCE(v.c_high, 0), "
                    + "    s.violation_critical_count = COALESCE(v.c_critical, 0), "
                    + "    s.fullscreen_exit_count = COALESCE(v.c_fullscreen, s.fullscreen_exit_count) "
                    + "WHERE v.session_id IS NOT NULL "
                    + "  AND s.violation_low_count = 0 AND s.violation_medium_count = 0 "
                    + "  AND s.violation_high_count = 0 AND s.violation_critical_count = 0");

                // Termination facts for already-terminated sessions (legacy rows only).
                jdbcTemplate.execute(
                    "UPDATE proctoring_sessions "
                    + "SET termination_reason_final = COALESCE(termination_reason_final, rejection_reason), "
                    + "    terminated_at = COALESCE(terminated_at, ended_at, rejected_at) "
                    + "WHERE status = 'TERMINATED' AND termination_reason_final IS NULL");
            } catch (Exception ex) {
                log.warn("proctoring evidence retention guard skipped: {}", ex.getMessage());
            }

            // V076/V060/V012/V071 guards. These columns were created by SQL
            // migration files only, with no runtime guard, so a database reset
            // that ran only the guard chain came up without them and the
            // entities then failed ddl-auto=validate. Guarding them makes the
            // chain self-sufficient.
            try {
                ensureColumn(jdbcTemplate, "assessment_results", "final_status",
                        "ENUM('PENDING','CLEARED','NOT_CLEARED','BLOCKED') NOT NULL DEFAULT 'PENDING'");
                ensureColumn(jdbcTemplate, "assessment_results", "verdict_reason", "VARCHAR(1000) NULL");
                ensureColumn(jdbcTemplate, "assessment_results", "published", "BOOLEAN NOT NULL DEFAULT TRUE");
                ensureColumn(jdbcTemplate, "assessment_sections", "marks_per_question", "INT NULL");
            } catch (Exception ex) {
                log.warn("result/section column guards skipped: {}", ex.getMessage());
            }

            // V082: retire the proctoring-session APPROVAL state machine. The
            // attendance roll call is the single source of truth for launch
            // eligibility, so the session no longer has an approval state.
            // The columns are kept (historical rows keep their values) but the
            // status enum loses 'PENDING_APPROVAL'.
            try {
                jdbcTemplate.execute(
                    "UPDATE proctoring_sessions SET status = 'APPROVED' WHERE status = 'PENDING_APPROVAL'");
            } catch (Exception ex) {
                log.warn("Could not map legacy PENDING_APPROVAL sessions: {}", ex.getMessage());
            }
            try {
                jdbcTemplate.execute(
                    "ALTER TABLE proctoring_sessions MODIFY COLUMN status ENUM('APPROVED','COMPLETED','ENDED'," +
                    "'INVALIDATED','IN_PROGRESS','RECONNECTED','REJECTED','TERMINATED','INTERRUPTED','EXPIRED','ABANDONED') NOT NULL DEFAULT 'APPROVED'");
                log.info("proctoring_sessions.status: ensured all lifecycle states exist");
            } catch (Exception ex) {
                log.warn("Could not ensure lifecycle session status values: {}", ex.getMessage());
            }
            if (columnExists(jdbcTemplate, "proctoring_sessions", "approval_status")) {
                try {
                    jdbcTemplate.execute(
                        "ALTER TABLE proctoring_sessions MODIFY COLUMN approval_status " +
                        "ENUM('APPROVED','PENDING','REJECTED') NOT NULL DEFAULT 'APPROVED'");
                    log.info("proctoring_sessions.approval_status: deprecated, defaulting to APPROVED");
                } catch (Exception ex) {
                    log.warn("Could not default the deprecated approval_status column: {}", ex.getMessage());
                }
            }

            // V076: "at most one live quiz attempt per (student, quiz)".
            // The application serialises attempt creation per (student, quiz),
            // but the durable invariant belongs in the database: opening a quiz
            // is a GET, so a double-click / second tab can race the read that
            // looks for an existing live attempt and create a SECOND one with a
            // different frozen question set. The generated column is 1 while the
            // attempt is unsubmitted and NULL once submitted, and MySQL does not
            // compare NULLs in a unique index — so submitted attempts are
            // unconstrained while live ones are limited to one per pair.
            try {
                ensureSingleLiveQuizAttempt(jdbcTemplate);
            } catch (Exception ex) {
                log.warn("quiz attempt live-attempt guard skipped: {}", ex.getMessage());
            }

            try {
                cleanupCodingQuestionTypes(jdbcTemplate);
            } catch (Exception ex) {
                log.warn("coding question types cleanup skipped: {}", ex.getMessage());
            }
        };
    }

    private void cleanupCodingQuestionTypes(JdbcTemplate jdbcTemplate) {
        safeExecute(jdbcTemplate,
            "UPDATE assessment_questions "
            + "SET question_type = NULL "
            + "WHERE (options_json IS NULL OR options_json = '' OR options_json = '[]') "
            + "  AND (question_type IS NOT NULL AND question_type != 'FILL_BLANK')");
    }

    /**
     * Adds the {@code live_marker} generated column and the
     * {@code uq_quizattempt_live} unique index that enforce a single live
     * (unsubmitted) quiz attempt per (student, quiz).
     *
     * <p>Existing duplicates are closed first — keeping the newest attempt live
     * and marking the older ones submitted — because a unique index cannot be
     * created while duplicates exist.
     */
    private void ensureSingleLiveQuizAttempt(JdbcTemplate jdbcTemplate) {
        // Close pre-existing duplicates and past-deadline attempts so the live index stays healthy.
        try {
            jdbcTemplate.execute(
                "UPDATE quizattempts a "
                + "JOIN (SELECT attempt_id FROM ("
                + "    SELECT attempt_id, ROW_NUMBER() OVER ("
                + "        PARTITION BY user_id, quiz_id ORDER BY attempt_date DESC, attempt_id DESC"
                + "    ) AS rn FROM quizattempts WHERE submitted_at IS NULL"
                + ") ranked WHERE ranked.rn > 1"
                + ") older ON older.attempt_id = a.attempt_id "
                + "SET a.submitted_at = COALESCE(a.deadline_at, NOW()) "
                + "WHERE a.submitted_at IS NULL");

            jdbcTemplate.execute(
                "UPDATE quizattempts "
                + "SET submitted_at = COALESCE(deadline_at, NOW()) "
                + "WHERE submitted_at IS NULL AND deadline_at IS NOT NULL AND deadline_at < NOW()");
        } catch (Exception ex) {
            log.warn("Could not close duplicate live quiz attempts: {}", ex.getMessage());
        }

        if (!columnExists(jdbcTemplate, "quizattempts", "live_marker")) {
            try {
                jdbcTemplate.execute("ALTER TABLE quizattempts ADD COLUMN live_marker TINYINT "
                        + "GENERATED ALWAYS AS (IF(submitted_at IS NULL, 1, NULL)) STORED");
                log.info("Added missing column quizattempts.live_marker");
            } catch (Exception ex) {
                log.warn("Could not ensure column quizattempts.live_marker: {}", ex.getMessage());
                return;
            }
        }

        if (indexExists(jdbcTemplate, "quizattempts", "uq_quizattempt_live")) {
            return;
        }
        try {
            jdbcTemplate.execute("CREATE UNIQUE INDEX uq_quizattempt_live "
                    + "ON quizattempts (user_id, quiz_id, live_marker)");
            log.info("Added unique index quizattempts.uq_quizattempt_live");
        } catch (Exception ex) {
            log.warn("Could not add index quizattempts.uq_quizattempt_live: {}", ex.getMessage());
        }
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
            // A table that no longer exists (e.g. the legacy `assessment_slots`,
            // dropped by the booking rework) is an expected outcome here, not a
            // problem worth a WARN on every boot.
            if (isAlreadyApplied(ex)) {
                log.debug("Schema guard already applied (skipped): {}.{}", table, column);
                return;
            }
            log.warn("Could not ensure column {}.{}: {}", table, column, ex.getMessage());
        }
    }

    /**
     * Slot dates/capacity are now owned by the booking/allocation tables. Keeping
     * the old NOT NULL columns on assessments makes inserts fail because the
     * current entity deliberately does not populate them.
     */
    /**
     * Course.courseId is mapped with {@code GenerationType.IDENTITY} (like every
     * other entity), but schemas created while it used {@code GenerationType.AUTO}
     * have no AUTO_INCREMENT on {@code courses.course_id} and a legacy
     * {@code courses_seq} emulation table that issued negative IDs. Repair both,
     * idempotently.
     */
    private void ensureCourseIdAutoIncrement(JdbcTemplate jdbcTemplate) {
        try {
            Integer missing = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.COLUMNS " +
                            "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'courses' " +
                            "AND COLUMN_NAME = 'course_id' AND EXTRA NOT LIKE '%auto_increment%'",
                    Integer.class);
            if (missing != null && missing > 0) {
                // course_id is referenced by a dozen foreign keys, and MySQL refuses
                // MODIFY on an FK-referenced column while checks are on (error 1833).
                // Adding AUTO_INCREMENT does not alter the FK-compatible type, so
                // suspending the checks for this single DDL is safe.
                jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS=0");
                try {
                    safeExecute(jdbcTemplate,
                            "ALTER TABLE courses MODIFY COLUMN course_id INT NOT NULL AUTO_INCREMENT");
                    log.info("Repaired courses.course_id: missing AUTO_INCREMENT restored");
                } finally {
                    jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS=1");
                }
            }
        } catch (Exception ex) {
            log.warn("Could not verify courses.course_id AUTO_INCREMENT: {}", ex.getMessage());
        }
        // Only the legacy AUTO strategy creates this table; nothing reads it once the
        // column is a real auto-increment key.
        safeExecute(jdbcTemplate, "DROP TABLE IF EXISTS courses_seq");
    }

    private void dropLegacyAssessmentSlotColumns(JdbcTemplate jdbcTemplate) {
        String[] columns = {
                "slot_start_date", "slot_end_date", "slot_start_hour",
                "slot_end_hour", "total_slots", "capacity_per_slot", "booked_slots",
                "show_detailed_result", "show_proctoring_info"
        };
        for (String column : columns) {
            try {
                Integer count = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM information_schema.COLUMNS " +
                                "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessments' " +
                                "AND COLUMN_NAME = ?",
                        Integer.class, column);
                if (count != null && count > 0) {
                    safeExecute(jdbcTemplate, "ALTER TABLE assessments DROP COLUMN `" + column + "`");
                    log.info("Removed obsolete assessments.{} column", column);
                }
            } catch (Exception ex) {
                log.warn("Could not remove obsolete assessments.{} column: {}", column, ex.getMessage());
            }
        }
    }

    /**
     * Runs a DDL/DML guard statement without letting a failure abort the rest of
     * the migration chain.
     *
     * <p>This is the whole point of the helper. The guard block used to be ONE
     * giant try/catch, so a single failing statement (for example an
     * {@code UPDATE} against a column that a given schema does not have) skipped
     * every guard below it — including the {@code ai_capacity_leases} table
     * creation, which is how the AI capacity reconciler ended up warning every
     * 60 seconds about a missing table. Each statement is now isolated, so one
     * failure degrades to a single warning and the rest of the chain still runs.
     *
     * <p>Package-private so {@code SchemaMigrationGuardToleranceTest} can pin that
     * contract directly; it is not part of the bean's public surface.
     */
    void safeExecute(JdbcTemplate jdbcTemplate, String sql) {
        try {
            jdbcTemplate.execute(sql);
        } catch (Exception ex) {
            logGuardFailure(sql, ex);
        }
    }

    /** Variant of {@link #safeExecute} for DML statements. */
    void safeUpdate(JdbcTemplate jdbcTemplate, String sql) {
        try {
            jdbcTemplate.update(sql);
        } catch (Exception ex) {
            logGuardFailure(sql, ex);
        }
    }

    /**
     * Logs a failed guard statement without letting it abort the chain.
     *
     * <p>"Already applied" outcomes (the column exists, the FK is already there,
     * the legacy table is gone) are EXPECTED on a database that has been
     * migrated before, so they are logged at DEBUG. Anything else is a real
     * problem and is logged at WARN with the statement text, so the log stays
     * actionable instead of being buried in benign noise on every boot.
     */
    private void logGuardFailure(String sql, Exception ex) {
        if (isAlreadyApplied(ex)) {
            log.debug("Schema guard already applied (skipped): {}", firstLine(sql));
            return;
        }
        log.warn("Schema guard statement failed (continuing with the remaining guards): {} — {}",
                firstLine(sql), ex.getMessage());
    }

    /**
     * True when the failure means "this guard has already run" rather than
     * "this guard is broken".
     *
     * <p>MySQL error codes: 1050 table exists, 1060 duplicate column,
     * 1061 duplicate key name, 1091 cannot drop a missing index/column,
     * 1146 no such table, 1826 duplicate foreign key constraint name.
     */
    private boolean isAlreadyApplied(Throwable ex) {
        Throwable cause = ex;
        while (cause != null) {
            if (cause instanceof java.sql.SQLException sqlEx) {
                int code = sqlEx.getErrorCode();
                if (code == 1050 || code == 1060 || code == 1061
                        || code == 1091 || code == 1146 || code == 1826) {
                    return true;
                }
            }
            cause = cause.getCause();
        }
        return false;
    }

    /** Trims a SQL statement down to its first line for readable logs. */
    private String firstLine(String sql) {
        if (sql == null) {
            return "";
        }
        String trimmed = sql.trim().replaceAll("\\s+", " ");
        return trimmed.length() > 160 ? trimmed.substring(0, 160) + "…" : trimmed;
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

    /**
     * Rebuilds the {@code assessment_attempts.booking_id} foreign key as
     * {@code ON DELETE SET NULL} if it is not already.
     *
     * <p>The constraint is located by COLUMN, not by name: V045 created it as
     * {@code fk_attempt_booking}, but a schema generated by {@code ddl-auto} carries an
     * auto-named constraint instead, so name-based lookups silently find nothing. Runs in
     * its own try/catch because this migration class wraps sibling statements in one block
     * whose failure would otherwise skip unrelated guards.</p>
     *
     * <p>Best-effort by design: a failure here must never block application startup, so it
     * only logs. It is a safety net behind the V081 SQL migration, not a replacement.</p>
     */
    private void ensureAttemptBookingFkSetNull(JdbcTemplate jdbcTemplate) {
        try {
            List<String> fks = jdbcTemplate.queryForList(
                    "SELECT rc.CONSTRAINT_NAME FROM information_schema.REFERENTIAL_CONSTRAINTS rc "
                            + "JOIN information_schema.KEY_COLUMN_USAGE kcu "
                            + "  ON kcu.CONSTRAINT_NAME = rc.CONSTRAINT_NAME "
                            + "  AND kcu.CONSTRAINT_SCHEMA = rc.CONSTRAINT_SCHEMA "
                            + "WHERE rc.CONSTRAINT_SCHEMA = DATABASE() "
                            + "  AND rc.TABLE_NAME = 'assessment_attempts' "
                            + "  AND kcu.COLUMN_NAME = 'booking_id'",
                    String.class);
            if (fks.isEmpty()) {
                return; // column or FK absent (e.g. legacy schema) — nothing to align
            }
            String fk = fks.get(0);
            String rule = jdbcTemplate.queryForObject(
                    "SELECT DELETE_RULE FROM information_schema.REFERENTIAL_CONSTRAINTS "
                            + "WHERE CONSTRAINT_SCHEMA = DATABASE() AND CONSTRAINT_NAME = ?",
                    String.class, fk);
            if ("SET NULL".equalsIgnoreCase(rule)) {
                return;
            }
            jdbcTemplate.execute("ALTER TABLE assessment_attempts DROP FOREIGN KEY `" + fk + "`");
            jdbcTemplate.execute("ALTER TABLE assessment_attempts ADD CONSTRAINT `" + fk
                    + "` FOREIGN KEY (booking_id) REFERENCES student_bookings(booking_id) ON DELETE SET NULL");
            log.info("Rebuilt {}.booking_id FK as ON DELETE SET NULL (was {})", "assessment_attempts", rule);
        } catch (Exception ex) {
            log.warn("Could not align assessment_attempts.booking_id FK to ON DELETE SET NULL: {}",
                    ex.getMessage());
        }
    }

    /**
     * Aligns one {@code assessment_attendance} pointer at a foreign key on
     * {@code ON DELETE SET NULL} (V074), widening the column to NULL first when needed.
     *
     * <p>Attendance is a HISTORY of a transient row: the retention sweep deletes expired
     * {@code student_bookings} and {@code booking_slots} together with their slot after the
     * admin-configured {@code booking_slot_cleanup_hours}. A CASCADE parent therefore
     * destroys the PRESENT/ABSENT mark, its marker and its timestamp, and a NO ACTION
     * parent refuses the delete outright — the per-slot sweep transaction rolls back and
     * one marked student blocks their own slot's cleanup forever. SET NULL is strictly
     * weaker than both, so applying it can never turn a previously successful delete into
     * a failure, and the audit row (status, markedBy, markedAt) survives with only its
     * pointer cleared.</p>
     *
     * <p>Located by COLUMN, not name: the live constraint on {@code booking_id} is the
     * V080-named {@code fk_attendance_booking} while {@code slot_id} carries a
     * Hibernate auto-name, and a fresh schema may carry neither. Best-effort by design —
     * it only logs, never blocks startup, and sits behind the V074 SQL migration rather
     * than replacing it.</p>
     *
     * @param column {@code booking_id} or {@code slot_id}
     */
    private void ensureAttendanceFkSetNull(JdbcTemplate jdbcTemplate, String column) {
        try {
            String refTable = switch (column) {
                case "booking_id" -> "student_bookings";
                case "slot_id" -> "booking_slots";
                default -> null;
            };
            if (refTable == null) {
                return;
            }

            // MySQL refuses an ON DELETE SET NULL FK on a NOT NULL column (error 1832),
            // so widen first — idempotent, and harmless when already nullable.
            String nullable = jdbcTemplate.queryForObject(
                    "SELECT IS_NULLABLE FROM information_schema.COLUMNS "
                            + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'assessment_attendance' "
                            + "AND COLUMN_NAME = ?",
                    String.class, column);
            if ("NO".equalsIgnoreCase(nullable)) {
                jdbcTemplate.execute("ALTER TABLE assessment_attendance MODIFY COLUMN "
                        + column + " BIGINT NULL");
            }

            List<String> fks = jdbcTemplate.queryForList(
                    "SELECT rc.CONSTRAINT_NAME FROM information_schema.REFERENTIAL_CONSTRAINTS rc "
                            + "JOIN information_schema.KEY_COLUMN_USAGE kcu "
                            + "  ON kcu.CONSTRAINT_NAME = rc.CONSTRAINT_NAME "
                            + "  AND kcu.CONSTRAINT_SCHEMA = rc.CONSTRAINT_SCHEMA "
                            + "WHERE rc.CONSTRAINT_SCHEMA = DATABASE() "
                            + "  AND rc.TABLE_NAME = 'assessment_attendance' "
                            + "  AND kcu.COLUMN_NAME = ?",
                    String.class, column);
            if (fks.isEmpty()) {
                return; // no FK on this column (e.g. a schema that never declared one)
            }
            String fk = fks.get(0);
            String rule = jdbcTemplate.queryForObject(
                    "SELECT DELETE_RULE FROM information_schema.REFERENTIAL_CONSTRAINTS "
                            + "WHERE CONSTRAINT_SCHEMA = DATABASE() AND CONSTRAINT_NAME = ?",
                    String.class, fk);
            if ("SET NULL".equalsIgnoreCase(rule)) {
                return;
            }
            jdbcTemplate.execute("ALTER TABLE assessment_attendance DROP FOREIGN KEY `" + fk + "`");
            jdbcTemplate.execute("ALTER TABLE assessment_attendance ADD CONSTRAINT `" + fk
                    + "` FOREIGN KEY (" + column + ") REFERENCES " + refTable
                    + "(" + (column.equals("slot_id") ? "slot_id" : "booking_id") + ") ON DELETE SET NULL");
            log.info("Rebuilt assessment_attendance.{} FK as ON DELETE SET NULL (was {})", column, rule);
        } catch (Exception ex) {
            log.warn("Could not align assessment_attendance.{} FK to ON DELETE SET NULL: {}",
                    column, ex.getMessage());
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
