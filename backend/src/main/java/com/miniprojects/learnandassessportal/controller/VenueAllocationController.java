package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.AllocationEligibilityRequest;
import com.miniprojects.learnandassessportal.dto.AllocationScheduleRequest;
import com.miniprojects.learnandassessportal.dto.VenueAllocationRequest;
import com.miniprojects.learnandassessportal.model.AllocationEligibility;
import com.miniprojects.learnandassessportal.model.AllocationSchedule;
import com.miniprojects.learnandassessportal.model.VenueAllocation;
import com.miniprojects.learnandassessportal.service.AdminAuditRecorder;
import com.miniprojects.learnandassessportal.service.AllocationEligibilityService;
import com.miniprojects.learnandassessportal.service.AllocationScheduleService;
import com.miniprojects.learnandassessportal.service.VenueAllocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Admin venue-allocation management: venues, allocations, schedules and
 * eligibility. The current system manages venue capacity through the Venue
 * entity and AllocationEligibility, with venue allocation happening
 * automatically at booking time (see {@link BookingSlotController} and
 * {@link VenueController}).
 */
@RestController
@RequestMapping("/api/admin/venue-allocations")
@RequiredArgsConstructor
public class VenueAllocationController {

    private final VenueAllocationService allocationService;
    private final AllocationEligibilityService eligibilityService;
    private final AllocationScheduleService scheduleService;
    private final AdminAuditRecorder adminAuditRecorder;

    // ─── Allocation CRUD ────────────────────────────────────────────

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public ResponseEntity<List<VenueAllocation>> listAll(
            @RequestParam(required = false) Long venueId) {
        if (venueId != null) {
            return ResponseEntity.ok(allocationService.listByVenue(venueId));
        }
        return ResponseEntity.ok(allocationService.listAll());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{id}")
    public ResponseEntity<VenueAllocation> getById(@PathVariable Long id) {
        return ResponseEntity.ok(allocationService.getById(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ResponseEntity<VenueAllocation> create(@RequestBody VenueAllocationRequest request) {
        VenueAllocation created = allocationService.create(request);
        adminAuditRecorder.record("VENUE_ALLOCATION", created.getAllocationId(),
                "ALLOCATION_CREATED", null, "Allocation created for venue "
                        + (created.getVenue() == null ? null : created.getVenue().getVenueId()));
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public ResponseEntity<VenueAllocation> update(@PathVariable Long id,
            @RequestBody VenueAllocationRequest request) {
        VenueAllocation updated = allocationService.update(id, request);
        adminAuditRecorder.record("VENUE_ALLOCATION", id, "ALLOCATION_UPDATED", null,
                "Capacity/window updated");
        return ResponseEntity.ok(updated);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> delete(@PathVariable Long id) {
        allocationService.delete(id);
        adminAuditRecorder.record("VENUE_ALLOCATION", id, "ALLOCATION_DELETED", null, null,
                "Allocation removed");
        return ResponseEntity.ok(Map.of("message", "Allocation deleted successfully"));
    }

    // ─── Eligibility Management ─────────────────────────────────────

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{allocationId}/eligibilities")
    public ResponseEntity<List<AllocationEligibility>> listEligibilities(
            @PathVariable Long allocationId) {
        return ResponseEntity.ok(eligibilityService.listByAllocation(allocationId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{allocationId}/eligibilities")
    public ResponseEntity<AllocationEligibility> addEligibility(
            @PathVariable Long allocationId,
            @RequestBody AllocationEligibilityRequest request) {
        AllocationEligibility created = eligibilityService.addEligibility(allocationId, request);
        adminAuditRecorder.record("ALLOCATION_ELIGIBILITY", created.getEligibilityId(),
                "ALLOCATION_ELIGIBILITY_ADDED", null, "Allocation " + allocationId);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{allocationId}/eligibilities/{eligibilityId}")
    public ResponseEntity<AllocationEligibility> updateEligibility(
            @PathVariable Long allocationId,
            @PathVariable Long eligibilityId,
            @RequestBody AllocationEligibilityRequest request) {
        AllocationEligibility updated = eligibilityService.updateEligibility(
                allocationId, eligibilityId, request);
        adminAuditRecorder.record("ALLOCATION_ELIGIBILITY", eligibilityId,
                "ALLOCATION_ELIGIBILITY_UPDATED", null, "Allocation " + allocationId);
        return ResponseEntity.ok(updated);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{allocationId}/eligibilities/{eligibilityId}")
    public ResponseEntity<Map<String, String>> removeEligibility(
            @PathVariable Long allocationId,
            @PathVariable Long eligibilityId) {
        eligibilityService.removeEligibility(eligibilityId);
        adminAuditRecorder.record("ALLOCATION_ELIGIBILITY", eligibilityId,
                "ALLOCATION_ELIGIBILITY_REMOVED", null, null, "Allocation " + allocationId);
        return ResponseEntity.ok(Map.of("message", "Eligibility removed"));
    }

    // ─── Schedule Management ────────────────────────────────────────

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/{allocationId}/schedules")
    public ResponseEntity<List<AllocationSchedule>> listSchedules(
            @PathVariable Long allocationId) {
        return ResponseEntity.ok(scheduleService.listByAllocation(allocationId));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{allocationId}/schedules")
    public ResponseEntity<AllocationSchedule> createSchedule(
            @PathVariable Long allocationId,
            @RequestBody AllocationScheduleRequest request) {
        AllocationSchedule created = scheduleService.create(allocationId, request);
        adminAuditRecorder.record("ALLOCATION_SCHEDULE", created.getScheduleId(),
                "SCHEDULE_CREATED", null, "Allocation " + allocationId);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{allocationId}/schedules/{scheduleId}")
    public ResponseEntity<AllocationSchedule> updateSchedule(
            @PathVariable Long allocationId,
            @PathVariable Long scheduleId,
            @RequestBody AllocationScheduleRequest request) {
        AllocationSchedule updated = scheduleService.update(scheduleId, request);
        adminAuditRecorder.record("ALLOCATION_SCHEDULE", scheduleId, "SCHEDULE_UPDATED", null,
                "Allocation " + allocationId);
        return ResponseEntity.ok(updated);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{allocationId}/schedules/{scheduleId}")
    public ResponseEntity<Map<String, String>> deleteSchedule(
            @PathVariable Long allocationId,
            @PathVariable Long scheduleId) {
        scheduleService.delete(scheduleId);
        adminAuditRecorder.record("ALLOCATION_SCHEDULE", scheduleId, "SCHEDULE_DELETED", null, null,
                "Allocation " + allocationId);
        return ResponseEntity.ok(Map.of("message", "Schedule deleted successfully"));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{allocationId}/schedules/{scheduleId}/regenerate")
    public ResponseEntity<Map<String, Object>> regenerateSlots(
            @PathVariable Long allocationId,
            @PathVariable Long scheduleId) {
        int count = scheduleService.regenerateSlots(scheduleId);
        adminAuditRecorder.record("ALLOCATION_SCHEDULE", scheduleId, "SLOTS_REGENERATED", null,
                Map.of("slots", count), "Regenerated from schedule " + scheduleId);
        return ResponseEntity.ok(Map.of(
                "message", "Slots regenerated",
                "count", count,
                "slotCount", count));
    }
}
