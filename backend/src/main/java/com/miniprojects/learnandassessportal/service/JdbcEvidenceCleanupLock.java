package com.miniprojects.learnandassessportal.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * MySQL named-lock implementation of {@link EvidenceCleanupLock}.
 *
 * <p>{@code GET_LOCK}/{@code RELEASE_LOCK} are <em>per session</em>, so acquire and release
 * must happen on the same physical connection: the whole run therefore executes inside a
 * single {@link JdbcTemplate#execute(ConnectionCallback)} callback, which keeps one pooled
 * connection open for the (bounded) duration of the run while the JPA repositories use
 * their own connections. The lock is not transaction-scoped - it is released in a
 * {@code finally}, so a rolled-back batch can never leave the lock held.</p>
 *
 * <p>Timeout {@code 0} = return immediately when someone else holds it, so a manual admin
 * trigger during the scheduled sweep fails fast instead of queueing behind it.</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class JdbcEvidenceCleanupLock implements EvidenceCleanupLock {

    private static final String LOCK_NAME = "lap_evidence_cleanup";

    private final JdbcTemplate jdbcTemplate;

    @Override
    public boolean tryRunLocked(Runnable work) {
        Boolean ran = jdbcTemplate.execute((ConnectionCallback<Boolean>) connection -> {
            if (!acquire(connection)) {
                log.info("Evidence cleanup lock '{}' is held elsewhere - skipping this run", LOCK_NAME);
                return Boolean.FALSE;
            }
            try {
                work.run();
                return Boolean.TRUE;
            } finally {
                release(connection);
            }
        });
        return Boolean.TRUE.equals(ran);
    }

    private boolean acquire(Connection connection) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT GET_LOCK(?, 0)")) {
            ps.setString(1, LOCK_NAME);
            try (ResultSet rs = ps.executeQuery()) {
                boolean held = rs.next() && rs.getInt(1) == 1;
                if (held) {
                    log.debug("Acquired evidence cleanup lock '{}'", LOCK_NAME);
                }
                return held;
            }
        }
    }

    private void release(Connection connection) {
        try (PreparedStatement ps = connection.prepareStatement("SELECT RELEASE_LOCK(?)")) {
            ps.setString(1, LOCK_NAME);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && rs.getInt(1) != 1) {
                    log.warn("Evidence cleanup lock '{}' was not held on release", LOCK_NAME);
                }
            }
        } catch (SQLException ex) {
            log.warn("Failed to release evidence cleanup lock '{}': {}", LOCK_NAME, ex.getMessage());
        }
    }
}
