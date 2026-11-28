package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.Notification;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.NotificationRepository;
import com.miniprojects.learnandassessportal.repository.UserRepository;

import lombok.RequiredArgsConstructor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * In-app notification inbox (STU-A09).
 *
 * <p>Every emitter goes through {@link #notifyUser(Integer, String, String, String, String)},
 * which never throws: a notification is a courtesy on top of the business change, and a
 * failure to write one must never roll back (or 500) the result publication, verdict,
 * code-review reply or booking it describes. Failures are logged once and swallowed.</p>
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    /**
     * Writes one notification for a user id.
     *
     * <p>Best-effort by contract: an unknown user, a blank message or any persistence
     * error is logged and ignored, because the caller has already committed the real
     * business change.</p>
     *
     * <p><b>REQUIRES_NEW on purpose.</b> Every emitter runs inside the business
     * transaction it describes (a booking, a verdict, a publish, a reply). Joining that
     * transaction would let an inbox failure poison it — Hibernate marks a transaction
     * rollback-only when a statement fails even if the exception is caught — so a
     * courtesy message could turn into a 500 on a booking that was already valid. Its
     * own transaction also makes the call safe from an {@code afterCommit} callback,
     * where a plain {@code @Transactional} would silently join the just-finished
     * transaction and never flush. The trade-off is that a rollback of the OUTER
     * transaction can leave this row behind; that is acceptable for an inbox and is why
     * callers emit only after the durable write they describe.</p>
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyUser(Integer userId, String type, String title, String message, String link) {
        if (userId == null || title == null || title.isBlank() || message == null || message.isBlank()) {
            return;
        }
        try {
            User user = this.userRepository.findById(userId).orElse(null);
            if (user == null) {
                return;
            }
            this.notificationRepository.save(Notification.builder()
                    .user(user)
                    .type(type != null && !type.isBlank() ? type : "GENERAL")
                    .title(truncate(title, 200))
                    .message(truncate(message, 1000))
                    .link(truncate(link, 500))
                    .createdAt(LocalDateTime.now())
                    .build());
        } catch (RuntimeException ex) {
            // Never surface this to the caller: the business change is what matters.
            log.warn("Notification could not be stored for user {} (type={}): {}", userId, type, ex.toString());
        }
    }

    /** The caller's inbox, newest first (bounded to 50 rows). */
    @Transactional(readOnly = true)
    public Map<String, Object> list(Integer userId) {
        List<Map<String, Object>> items = this.notificationRepository
                .findTop50ByUser_UserIdOrderByCreatedAtDescNotificationIdDesc(userId)
                .stream()
                .map(this::toDto)
                .toList();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("notifications", items);
        body.put("unreadCount", this.notificationRepository.countByUser_UserIdAndReadAtIsNull(userId));
        return body;
    }

    @Transactional(readOnly = true)
    public long unreadCount(Integer userId) {
        return this.notificationRepository.countByUser_UserIdAndReadAtIsNull(userId);
    }

    /** Marks ONE row read; a foreign or unknown id is a 404, never a silent no-op. */
    @Transactional
    public Map<String, Object> markRead(Integer userId, Long notificationId) {
        Notification notification = this.notificationRepository
                .findByNotificationIdAndUser_UserId(notificationId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now());
            this.notificationRepository.save(notification);
        }
        return this.toDto(notification);
    }

    /** Marks the caller's whole inbox read. */
    @Transactional
    public Map<String, Object> markAllRead(Integer userId) {
        int updated = this.notificationRepository.markAllRead(userId, LocalDateTime.now());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("markedRead", updated);
        body.put("unreadCount", this.notificationRepository.countByUser_UserIdAndReadAtIsNull(userId));
        return body;
    }

    private Map<String, Object> toDto(Notification notification) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("notificationId", notification.getNotificationId());
        dto.put("type", notification.getType());
        dto.put("title", notification.getTitle());
        dto.put("message", notification.getMessage());
        dto.put("link", notification.getLink());
        dto.put("read", notification.getReadAt() != null);
        dto.put("createdAt", notification.getCreatedAt());
        return dto;
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
