package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.service.AdminAuditRecorder;
import com.miniprojects.learnandassessportal.service.BookingSlotAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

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
    private final AdminAuditRecorder adminAuditRecorder;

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
        Map<String, Object> created = bookingSlotAdminService.createSlot(request);
        adminAuditRecorder.record("BOOKING_SLOT", created.get("slotId"), "BOOKING_SLOT_CREATED",
                null, slotAuditView(created));
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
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
        Map<String, Object> before = slotAuditView(bookingSlotAdminService.getSlotDetails(id));
        Map<String, Object> updated = bookingSlotAdminService.updateSlot(id, request);
        adminAuditRecorder.record("BOOKING_SLOT", id, "BOOKING_SLOT_UPDATED", before,
                slotAuditView(updated));
        return ResponseEntity.ok(updated);
    }

    /**
     * PATCH /api/admin/booking-slots/{id}/instructor
     * Assign or reassign an instructor to a booking slot.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/{id}/instructor")
    public ResponseEntity<Map<String, Object>> assignInstructor(
            @PathVariable Long id,
            @RequestBody Map<String, Object> request) {
        Integer instructorId = request.containsKey("instructorId") && request.get("instructorId") != null
                ? (request.get("instructorId") instanceof Number
                        ? ((Number) request.get("instructorId")).intValue()
                        : Integer.parseInt(request.get("instructorId").toString().trim()))
                : null;
        Map<String, Object> before = slotAuditView(bookingSlotAdminService.getSlotDetails(id));
        Map<String, Object> updated = bookingSlotAdminService.assignInstructor(id, instructorId);
        adminAuditRecorder.record("BOOKING_SLOT", id, "BOOKING_SLOT_INSTRUCTOR_ASSIGNED", before,
                slotAuditView(updated), "Assigned instructor ID: " + instructorId);
        return ResponseEntity.ok(updated);
    }

    /**
     * DELETE /api/admin/booking-slots/{id}
     * Delete a booking slot (only if it has no active bookings).
     */
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteSlot(@PathVariable Long id) {
        Map<String, Object> before = slotAuditView(bookingSlotAdminService.getSlotDetails(id));
        bookingSlotAdminService.deleteSlot(id);
        adminAuditRecorder.record("BOOKING_SLOT", id, "BOOKING_SLOT_DELETED", before, null,
                "Slot removed; seat counters were reconciled");
        return ResponseEntity.ok(Map.of("message", "Booking slot deleted successfully"));
    }

    /**
     * POST /api/admin/booking-slots/bulk-delete
     * Bulk delete booking slots by status (EXPIRED, ACTIVE, CLOSED, ARCHIVED, ALL) or list of slot IDs.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/bulk-delete")
    public ResponseEntity<Map<String, Object>> bulkDeleteSlots(
            @RequestBody Map<String, Object> request) {
        Map<String, Object> result = bookingSlotAdminService.bulkDeleteSlots(request);
        adminAuditRecorder.record("BOOKING_SLOT", "bulk", "BOOKING_SLOTS_BULK_DELETED",
                null, result, "Bulk deleted booking slots");
        return ResponseEntity.ok(result);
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
        java.time.LocalDateTime opensAt = parseOptionalDateTime(body, "opensAt");
        java.time.LocalDateTime closesAt = parseOptionalDateTime(body, "closesAt");
        Map<String, Object> generated = bookingSlotAdminService.bulkGenerateSlots(allocationId, selectedDates, opensAt, closesAt);
        Map<String, Object> auditDetails = new java.util.LinkedHashMap<>();
        auditDetails.put("totalGenerated", generated.getOrDefault("totalGenerated", 0));
        auditDetails.put("totalSynced", generated.getOrDefault("totalSynced", 0));
        auditDetails.put("totalSkipped", generated.getOrDefault("totalSkipped", 0));
        if (opensAt != null) {
            auditDetails.put("opensAt", opensAt.toString());
        }
        if (closesAt != null) {
            auditDetails.put("closesAt", closesAt.toString());
        }
        adminAuditRecorder.record("BOOKING_SLOT", allocationId == null ? "all" : allocationId,
                "BOOKING_SLOTS_GENERATED", null, auditDetails,
                "Bulk generation from allocation schedules");
        return ResponseEntity.ok(generated);
    }

    private static java.time.LocalDateTime parseOptionalDateTime(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val == null || val.toString().trim().isEmpty()) return null;
        String s = val.toString().trim();
        try {
            return java.time.LocalDateTime.parse(s);
        } catch (Exception e) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    key + " must be a valid date & time (yyyy-MM-ddTHH:mm)");
        }
    }

    /** Stable, small audit view — never the whole enriched payload. */
    private static Map<String, Object> slotAuditView(Map<String, Object> slot) {
        Map<String, Object> view = new java.util.LinkedHashMap<>();
        view.put("slotId", slot.get("slotId"));
        view.put("startDateTime", slot.get("startDateTime"));
        view.put("endDateTime", slot.get("endDateTime"));
        view.put("maxCapacity", slot.get("maxCapacity"));
        view.put("status", slot.get("status"));
        return view;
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
