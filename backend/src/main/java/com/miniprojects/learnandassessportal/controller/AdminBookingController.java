package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.AdminBookingRequest;
import com.miniprojects.learnandassessportal.service.AdminAuditRecorder;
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
    private final AdminAuditRecorder adminAuditRecorder;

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
        Map<String, Object> created = adminBookingService.create(
                request.getAssessmentId(), request.getSlotId(),
                request.getStudentId(), request.getStudentEmail(),
                userDetails.getUsername());
        adminAuditRecorder.record("STUDENT_BOOKING", created.get("bookingId"), "BOOKING_CREATED",
                null, bookingAuditView(created),
                "Booked on behalf of a student by " + userDetails.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/{bookingId}/cancel")
    public ResponseEntity<Map<String, Object>> cancel(
            @PathVariable Long bookingId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Map<String, Object> cancelled = adminBookingService.cancel(bookingId, userDetails.getUsername());
        adminAuditRecorder.record("STUDENT_BOOKING", bookingId, "BOOKING_CANCELLED", null,
                bookingAuditView(cancelled), "Cancelled via the Admin console");
        return ResponseEntity.ok(cancelled);
    }

    @PutMapping("/{bookingId}")
    public ResponseEntity<Map<String, Object>> move(
            @PathVariable Long bookingId,
            @RequestBody Map<String, Object> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        Map<String, Object> moved = adminBookingService.move(
                bookingId, number(body.get("slotId")), userDetails.getUsername());
        adminAuditRecorder.record("STUDENT_BOOKING", bookingId, "BOOKING_MOVED", null,
                bookingAuditView(moved), "Moved by " + userDetails.getUsername());
        return ResponseEntity.ok(moved);
    }

    @DeleteMapping("/{bookingId}")
    public ResponseEntity<Map<String, Object>> remove(
            @PathVariable Long bookingId,
            @AuthenticationPrincipal UserDetails userDetails) {
        Map<String, Object> removed = adminBookingService.remove(bookingId, userDetails.getUsername());
        adminAuditRecorder.record("STUDENT_BOOKING", bookingId, "BOOKING_REMOVED", null,
                bookingAuditView(removed), "Removed by " + userDetails.getUsername());
        return ResponseEntity.ok(removed);
    }

    private static Map<String, Object> bookingAuditView(Map<String, Object> booking) {
        Map<String, Object> view = new java.util.LinkedHashMap<>();
        view.put("bookingId", booking.get("bookingId"));
        view.put("status", booking.get("status"));
        view.put("slotId", booking.get("slotId"));
        view.put("studentId", booking.get("studentId"));
        return view;
    }

    private static Long number(Object value) {
        if (value == null) return null;
        if (value instanceof Number n) return n.longValue();
        return Long.valueOf(value.toString());
    }
}
