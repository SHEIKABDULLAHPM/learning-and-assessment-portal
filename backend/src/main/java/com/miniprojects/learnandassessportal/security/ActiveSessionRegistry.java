package com.miniprojects.learnandassessportal.security;

import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;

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
 * The epoch is persisted on the user row (users.session_epoch) so enforcement is
 * identical on every backend instance. An in-memory map would let a token minted
 * on instance A be judged "stale" by instance B (which never saw the mint),
 * randomly logging students out once traffic is load-balanced / failed over —
 * breaking assessment sessions mid-exam. With the DB as the single source of
 * truth, all instances agree on the current epoch at all times.
 *
 * A user with no epoch yet (never logged in on this deployment / row null) is
 * treated as valid so enforcement is never stricter than the data supports.
 */
@Component
public class ActiveSessionRegistry {

    private final UserRepository userRepository;
    private final SecureRandom random = new SecureRandom();

    public ActiveSessionRegistry(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Mints a fresh epoch for the user, replacing any previous one. Returns the new epoch.
     */
    @Transactional
    public long mint(Long userId) {
        long epoch = Math.abs(random.nextLong());
        if (epoch == 0L) {
            epoch = 1L;
        }
        Integer id = userId == null ? null : userId.intValue();
        if (id != null) {
            final long newEpoch = epoch;
            userRepository.findById(id).ifPresent(user -> {
                user.setSessionEpoch(newEpoch);
                userRepository.save(user);
            });
        }
        return epoch;
    }

    /**
     * Reuses the user's current epoch (for a refresh rotation). If none has been minted
     * yet (e.g. backend restarted before the user logged in again), a fresh epoch is minted.
     */
    @Transactional
    public long reuseOrMint(Long userId) {
        Long epoch = readEpoch(userId);
        if (epoch != null) {
            return epoch;
        }
        return mint(userId);
    }

    /**
     * @return {@code true} if the token's epoch matches the user's active epoch, or if the
     *         user has no persisted epoch (no login yet) so enforcement is suspended.
     */
    @Transactional(readOnly = true)
    public boolean isValid(Long userId, Long epoch) {
        if (userId == null || epoch == null) {
            return true;
        }
        Long active = readEpoch(userId);
        if (active == null) {
            return true;
        }
        return active.equals(epoch);
    }

    /** Clears the stored epoch for a user (e.g. deliberate logout). */
    @Transactional
    public void clear(Long userId) {
        Integer id = userId == null ? null : userId.intValue();
        if (id != null) {
            userRepository.findById(id).ifPresent(user -> {
                user.setSessionEpoch(null);
                userRepository.save(user);
            });
        }
    }

    private Long readEpoch(Long userId) {
        if (userId == null) {
            return null;
        }
        return userRepository.findById(userId.intValue())
                .map(u -> u.getSessionEpoch())
                .orElse(null);
    }
}
