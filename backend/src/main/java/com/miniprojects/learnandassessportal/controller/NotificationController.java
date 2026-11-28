package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.NotificationService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/**
 * The signed-in user's own notification inbox (STU-A09).
 *
 * <p>The recipient is always derived from the authenticated principal — never from a
 * request parameter — so these endpoints cannot be pointed at another user's inbox. The
 * route family sits under {@code /api/notifications/**}, covered by the existing
 * {@code anyRequest().authenticated()} rule; every role has its own inbox.</p>
 */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final UserRepository userRepository;

    @GetMapping
    public ResponseEntity<Map<String, Object>> list(@AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(this.notificationService.list(this.resolveUser(userDetails).getUserId()));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<Map<String, Object>> unreadCount(@AuthenticationPrincipal UserDetails userDetails) {
        long count = this.notificationService.unreadCount(this.resolveUser(userDetails).getUserId());
        return ResponseEntity.ok(Map.of("unreadCount", count));
    }

    @PostMapping("/{notificationId}/read")
    public ResponseEntity<Map<String, Object>> markRead(
            @PathVariable Long notificationId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(this.notificationService.markRead(
                this.resolveUser(userDetails).getUserId(), notificationId));
    }

    @PostMapping("/read-all")
    public ResponseEntity<Map<String, Object>> markAllRead(@AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(this.notificationService.markAllRead(
                this.resolveUser(userDetails).getUserId()));
    }

    private User resolveUser(UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return this.userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }
}
