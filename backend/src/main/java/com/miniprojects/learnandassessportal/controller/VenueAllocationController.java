package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.AllocationEligibilityRequest;
import com.miniprojects.learnandassessportal.dto.AllocationScheduleRequest;
import com.miniprojects.learnandassessportal.dto.VenueAllocationRequest;
import com.miniprojects.learnandassessportal.model.AllocationEligibility;
import com.miniprojects.learnandassessportal.model.AllocationSchedule;
import com.miniprojects.learnandassessportal.model.VenueAllocation;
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
 * @deprecated This V1 controller is deprecated. The venue allocation functionality
 * is now managed internally by {@link BookingSlotController} and {@link VenueController}.
 *
 * The legacy system exposed venue allocations as a separate admin concept. The current system
 * manages venue capacity through the Venue entity and AllocationEligibility, with
 * venue allocation happening automatically at booking time.
 *
 * This controller remains functional for backward compatibility but should not be
 * used for new implementations. Use VenueController for venue management and
 * BookingSlotController for slot management.
 */
@Deprecated
@RestController
@RequestMapping("/api/admin/venue-allocations")
@RequiredArgsConstructor
public class VenueAllocationController {

    private final VenueAllocationService allocationService;
    private final AllocationEligibilityService eligibilityService;
    private final AllocationScheduleService scheduleService;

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
        return ResponseEntity.status(HttpStatus.CREATED).body(allocationService.create(request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public ResponseEntity<VenueAllocation> update(@PathVariable Long id,
            @RequestBody VenueAllocationRequest request) {
        return ResponseEntity.ok(allocationService.update(id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> delete(@PathVariable Long id) {
        allocationService.delete(id);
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
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(eligibilityService.addEligibility(allocationId, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{allocationId}/eligibilities/{eligibilityId}")
    public ResponseEntity<AllocationEligibility> updateEligibility(
            @PathVariable Long allocationId,
            @PathVariable Long eligibilityId,
            @RequestBody AllocationEligibilityRequest request) {
        return ResponseEntity.ok(eligibilityService.updateEligibility(allocationId, eligibilityId, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{allocationId}/eligibilities/{eligibilityId}")
    public ResponseEntity<Map<String, String>> removeEligibility(
            @PathVariable Long allocationId,
            @PathVariable Long eligibilityId) {
        eligibilityService.removeEligibility(eligibilityId);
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
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(scheduleService.create(allocationId, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{allocationId}/schedules/{scheduleId}")
    public ResponseEntity<AllocationSchedule> updateSchedule(
            @PathVariable Long allocationId,
            @PathVariable Long scheduleId,
            @RequestBody AllocationScheduleRequest request) {
        return ResponseEntity.ok(scheduleService.update(scheduleId, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{allocationId}/schedules/{scheduleId}")
    public ResponseEntity<Map<String, String>> deleteSchedule(
            @PathVariable Long allocationId,
            @PathVariable Long scheduleId) {
        scheduleService.delete(scheduleId);
        return ResponseEntity.ok(Map.of("message", "Schedule deleted successfully"));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{allocationId}/schedules/{scheduleId}/regenerate")
    public ResponseEntity<Map<String, Object>> regenerateSlots(
            @PathVariable Long allocationId,
            @PathVariable Long scheduleId) {
        int count = scheduleService.regenerateSlots(scheduleId);
        return ResponseEntity.ok(Map.of(
                "message", "Slots regenerated",
                "count", count,
                "slotCount", count));
    }
}
