package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.service.BookingSlotAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Admin REST API for managing Booking Slots as the primary booking entity.
 *
 * The Booking Slot is the primary entity for student booking.
 * A Booking Slot defines when a student can book, which course, level, and assessment are eligible,
 * what duration is required, and what venue allocations can be used.
 *
 * Flow: Admin creates Booking Slot → Students select eligible Slot → Backend allocates venue → Booking confirmed
 */
@RestController
@RequestMapping("/api/admin/booking-slots")
@RequiredArgsConstructor
public class BookingSlotController {

    private final BookingSlotAdminService bookingSlotAdminService;

    /**
     * GET /api/admin/booking-slots
     * List all booking slots with optional filtering.
     * Query params: assessmentId, courseId, status
     */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> listSlots(
            @RequestParam(required = false) Long assessmentId,
            @RequestParam(required = false) Integer courseId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(bookingSlotAdminService.listAllSlots(assessmentId, courseId, status));
    }

    /**
     * GET /api/admin/booking-slots/{id}
     * Get detailed information about a specific booking slot.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{id}")
    public ResponseEntity<Map<String, Object>> getSlotDetails(@PathVariable Long id) {
        return ResponseEntity.ok(bookingSlotAdminService.getSlotDetails(id));
    }

    /**
     * POST /api/admin/booking-slots
     * Create a new booking slot directly.
     * Required: startDateTime, durationMinutes, maxCapacity
     * Optional: opensAt, closesAt
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ResponseEntity<Map<String, Object>> createSlot(@RequestBody Map<String, Object> request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bookingSlotAdminService.createSlot(request));
    }

    /**
     * PUT /api/admin/booking-slots/{id}
     * Update a booking slot's configuration.
     * Can update: startDateTime, durationMinutes, maxCapacity, opensAt, closesAt, status
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public ResponseEntity<Map<String, Object>> updateSlot(
            @PathVariable Long id,
            @RequestBody Map<String, Object> request) {
        return ResponseEntity.ok(bookingSlotAdminService.updateSlot(id, request));
    }

    /**
     * DELETE /api/admin/booking-slots/{id}
     * Delete a booking slot (only if it has no active bookings).
     */
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteSlot(@PathVariable Long id) {
        bookingSlotAdminService.deleteSlot(id);
        return ResponseEntity.ok(Map.of("message", "Booking slot deleted successfully"));
    }

    /**
     * POST /api/admin/booking-slots/bulk-generate
     * Bulk generate slots from allocation schedules.
     * Body: { allocationId: Long, selectedDates: ["2026-09-15", ...] } (optional)
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/bulk-generate")
    public ResponseEntity<Map<String, Object>> bulkGenerateSlots(
            @RequestBody Map<String, Object> body) {
        Long allocationId = body.containsKey("allocationId")
                ? (body.get("allocationId") instanceof Number
                        ? ((Number) body.get("allocationId")).longValue() : null)
                : null;
        // Parse selected dates if provided
        List<java.time.LocalDate> selectedDates = null;
        if (body.containsKey("selectedDates") && body.get("selectedDates") instanceof List) {
            @SuppressWarnings("unchecked")
            List<String> dateStrings = (List<String>) body.get("selectedDates");
            selectedDates = dateStrings.stream()
                    .map(java.time.LocalDate::parse)
                    .collect(java.util.stream.Collectors.toList());
        }
        return ResponseEntity.ok(bookingSlotAdminService.bulkGenerateSlots(allocationId, selectedDates));
    }

    /**
     * GET /api/admin/booking-slots/stats
     * Get booking statistics for the dashboard.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getBookingStats() {
        return ResponseEntity.ok(bookingSlotAdminService.getBookingStats());
    }
}
