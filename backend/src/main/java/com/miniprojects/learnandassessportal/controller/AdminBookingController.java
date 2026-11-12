package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.AdminBookingRequest;
import com.miniprojects.learnandassessportal.service.AdminBookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/bookings")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminBookingController {

    private final AdminBookingService adminBookingService;

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> list(
            @RequestParam(required = false) Long assessmentId,
            @RequestParam(required = false) Long slotId,
            @RequestParam(required = false) Integer studentId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(adminBookingService.list(assessmentId, slotId, studentId, status));
    }

    @GetMapping("/{bookingId}")
    public ResponseEntity<Map<String, Object>> get(@PathVariable Long bookingId) {
        return ResponseEntity.ok(adminBookingService.get(bookingId));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> create(
            @Valid @RequestBody AdminBookingRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminBookingService.create(
                request.getAssessmentId(), request.getSlotId(),
                request.getStudentId(), request.getStudentEmail(),
                userDetails.getUsername()));
    }

    @PostMapping("/{bookingId}/cancel")
    public ResponseEntity<Map<String, Object>> cancel(
            @PathVariable Long bookingId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(adminBookingService.cancel(bookingId, userDetails.getUsername()));
    }

    @PutMapping("/{bookingId}")
    public ResponseEntity<Map<String, Object>> move(
            @PathVariable Long bookingId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(adminBookingService.move(
                bookingId, number(body.get("slotId")), userDetails.getUsername()));
    }

    @DeleteMapping("/{bookingId}")
    public ResponseEntity<Map<String, Object>> remove(
            @PathVariable Long bookingId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(adminBookingService.remove(bookingId, userDetails.getUsername()));
    }

    private static Long number(Object value) {
        if (value == null) return null;
        if (value instanceof Number n) return n.longValue();
        return Long.valueOf(value.toString());
    }
}
