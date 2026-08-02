package com.miniprojects.learnandassessportal.security;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Enforces single-session login by tracking a per-user "session epoch".
 *
 * A fresh epoch is minted on every new login/register, replacing the previous one.
 * Access tokens carry the epoch that was current when they were issued; refresh
 * rotations reuse the same epoch so a normal cookie refresh does NOT log the user
 * out. When the user logs in again from any device, the epoch advances and the
 * previous session's access tokens are immediately rejected by
 * {@link com.miniprojects.learnandassessportal.config.JwtAuthenticationFilter}.
 *
 * The map is intentionally in-memory (single backend instance). After a backend
 * restart the map is empty and enforcement is paused until the next login mints a
 * fresh epoch.
 */
@Component
public class ActiveSessionRegistry {

    private final ConcurrentHashMap<Long, Long> epochByUser = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    /**
     * Mints a fresh epoch for the user, replacing any previous one. Returns the new epoch.
     */
    public long mint(Long userId) {
        long epoch = Math.abs(random.nextLong());
        if (epoch == 0L) {
            epoch = 1L;
        }
        epochByUser.put(userId, epoch);
        return epoch;
    }

    /**
     * Reuses the user's current epoch (for a refresh rotation). If none has been minted
     * yet (e.g. backend restarted before the user logged in again), a fresh epoch is
     * minted.
     */
    public long reuseOrMint(Long userId) {
        Long epoch = epochByUser.get(userId);
        if (epoch != null) {
            return epoch;
        }
        return mint(userId);
    }

    /**
     * @return {@code true} if the token's epoch matches the user's active epoch, or if the
     *         registry holds no entry (no login yet / backend restarted) so enforcement is
     *         temporarily suspended.
     */
    public boolean isValid(Long userId, Long epoch) {
        if (userId == null || epoch == null) {
            return true;
        }
        Long active = epochByUser.get(userId);
        if (active == null) {
            return true;
        }
        return active.equals(epoch);
    }

    /** Clears the stored epoch for a user (e.g. deliberate logout). */
    public void clear(Long userId) {
        if (userId != null) {
            epochByUser.remove(userId);
        }
    }
}