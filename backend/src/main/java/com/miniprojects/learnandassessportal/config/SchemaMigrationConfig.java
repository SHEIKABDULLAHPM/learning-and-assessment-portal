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
                ensureUniqueIndex(jdbcTemplate, "assessment_submissions",
                        "uq_assessment_submissions_question", "assessment_id, question_id, student_id");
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
                jdbcTemplate.execute("INSERT INTO system_settings (id, enable_self_registration, enable_google_auth) " +
                    "VALUES (1, 1, 0) ON DUPLICATE KEY UPDATE id = id");
            } catch (Exception ex) {
                log.warn("Schema migration guard skipped or partially applied: {}", ex.getMessage());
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
        if (columnExists(jdbcTemplate, table, column)) {
            return;
        }
        String sql = "ALTER TABLE " + table + " ADD COLUMN " + column + " " + sqlType;
        jdbcTemplate.execute(sql);
        log.info("Added missing column {}.{}", table, column);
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
