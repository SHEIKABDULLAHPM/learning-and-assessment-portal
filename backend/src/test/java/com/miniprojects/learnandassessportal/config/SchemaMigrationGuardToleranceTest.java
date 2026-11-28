package com.miniprojects.learnandassessportal.config;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * ADM-16 — pins the guard contract of {@link SchemaMigrationConfig}.
 *
 * <p>The runtime guard block used to be one giant try/catch, so a single statement that
 * could not apply to a given schema aborted every guard below it. In production that is
 * how {@code ai_capacity_leases} ended up missing while the AI capacity reconciler warned
 * about it every 60 seconds. The fix is per-statement tolerance: each guard is issued
 * through {@code safeExecute}/{@code safeUpdate}, which swallow and log their own failure.
 * These tests pin exactly that, so a future refactor cannot quietly reintroduce the
 * abort-the-chain behaviour.</p>
 */
class SchemaMigrationGuardToleranceTest {

    /** The statement that blows up on a schema where the legacy table was already dropped. */
    private static final String LEGACY_BACKFILL =
            "UPDATE assessment_slots s JOIN assessments a ON s.assessment_id = a.assessment_id "
                    + "SET s.slot_index = 1 WHERE s.slot_index IS NULL";

    /** The guard that MUST still run afterwards (its absence was the observable bug). */
    private static final String LEASE_TABLE_GUARD =
            "CREATE TABLE IF NOT EXISTS ai_capacity_leases (id BIGINT NOT NULL AUTO_INCREMENT)";

    private final SchemaMigrationConfig config = new SchemaMigrationConfig();

    @Test
    void aFailingGuardStatementNeverEscapesTheRunner() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        doThrow(new DataAccessResourceFailureException("Table 'assessment_slots' doesn't exist"))
                .when(jdbcTemplate).execute(anyString());

        assertThatCode(() -> config.safeExecute(jdbcTemplate, LEGACY_BACKFILL))
                .as("a guard that cannot apply must degrade to a log line, not fail startup")
                .doesNotThrowAnyException();

        verify(jdbcTemplate).execute(LEGACY_BACKFILL);
    }

    @Test
    void theLegacyBackfillCannotSkipTheGuardsBelowIt() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        // First statement fails (legacy table gone), every later one succeeds.
        doThrow(new DataAccessResourceFailureException("Table 'assessment_slots' doesn't exist"))
                .doNothing()
                .when(jdbcTemplate).execute(anyString());

        config.safeExecute(jdbcTemplate, LEGACY_BACKFILL);
        config.safeExecute(jdbcTemplate, LEASE_TABLE_GUARD);

        InOrder order = inOrder(jdbcTemplate);
        order.verify(jdbcTemplate).execute(LEGACY_BACKFILL);
        order.verify(jdbcTemplate).execute(LEASE_TABLE_GUARD);
    }

    @Test
    void aFailingDmlGuardIsAlsoSwallowed() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        doThrow(new DataAccessResourceFailureException("Unknown column 'progress_status'"))
                .when(jdbcTemplate).update(anyString());

        assertThatCode(() -> config.safeUpdate(jdbcTemplate,
                "UPDATE level_progress SET progress_status = 'CLEARED'"))
                .doesNotThrowAnyException();

        // The very next guard still runs.
        config.safeExecute(jdbcTemplate, LEASE_TABLE_GUARD);
        verify(jdbcTemplate).execute(LEASE_TABLE_GUARD);
    }
}
