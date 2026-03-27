<<<<<<< Updated upstream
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

                ensureColumn(jdbcTemplate, "assessment_slots", "slot_date", "DATE NULL");
                ensureColumn(jdbcTemplate, "assessment_slots", "slot_time", "TIME NULL");
                ensureColumn(jdbcTemplate, "assessment_slots", "slot_index", "INT NULL");
                ensureColumn(jdbcTemplate, "assessment_results", "attempt_number", "INT NULL");

                dropLegacyUniqueIndexOnAssessmentSlots(jdbcTemplate);

                ensureColumn(jdbcTemplate, "refresh_tokens", "issued_at", "DATETIME NULL");
                ensureColumn(jdbcTemplate, "refresh_tokens", "created_at", "DATETIME NULL");
                ensureColumn(jdbcTemplate, "refresh_tokens", "revoked", "TINYINT(1) NOT NULL DEFAULT 0");

                // ADMIN role has been removed; normalize legacy records.
                jdbcTemplate.execute("UPDATE users SET role = 'FACULTY' WHERE role = 'ADMIN'");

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
                jdbcTemplate.execute("UPDATE refresh_tokens SET issued_at = NOW() WHERE issued_at IS NULL");
                jdbcTemplate.execute("UPDATE refresh_tokens SET created_at = issued_at WHERE created_at IS NULL");
                jdbcTemplate.execute("UPDATE refresh_tokens SET revoked = 0 WHERE revoked IS NULL");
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
}
=======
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

                ensureColumn(jdbcTemplate, "assessment_slots", "slot_date", "DATE NULL");
                ensureColumn(jdbcTemplate, "assessment_slots", "slot_time", "TIME NULL");
                ensureColumn(jdbcTemplate, "assessment_slots", "slot_index", "INT NULL");
                ensureColumn(jdbcTemplate, "assessment_results", "attempt_number", "INT NULL");

                dropLegacyUniqueIndexOnAssessmentSlots(jdbcTemplate);

                ensureColumn(jdbcTemplate, "refresh_tokens", "issued_at", "DATETIME NULL");
                ensureColumn(jdbcTemplate, "refresh_tokens", "created_at", "DATETIME NULL");
                ensureColumn(jdbcTemplate, "refresh_tokens", "revoked", "TINYINT(1) NOT NULL DEFAULT 0");

                // ADMIN role has been removed; normalize legacy records.
                jdbcTemplate.execute("UPDATE users SET role = 'FACULTY' WHERE role = 'ADMIN'");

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
                jdbcTemplate.execute("UPDATE refresh_tokens SET issued_at = NOW() WHERE issued_at IS NULL");
                jdbcTemplate.execute("UPDATE refresh_tokens SET created_at = issued_at WHERE created_at IS NULL");
                jdbcTemplate.execute("UPDATE refresh_tokens SET revoked = 0 WHERE revoked IS NULL");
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
}
>>>>>>> Stashed changes
