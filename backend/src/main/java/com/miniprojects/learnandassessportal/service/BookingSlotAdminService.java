package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Admin service for managing BookingSlot entities.
 *
 * Flow: Admin creates schedule → System generates slots → Students book slots
 *
 * This service provides:
 * - CRUD operations for booking slots
 * - Bulk slot generation from schedules
 * - Slot statistics for the dashboard
 * - Eligibility management
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookingSlotAdminService {

    private final BookingSlotRepository slotRepository;
    private final BookingSlotEligibilityRepository eligibilityRepository;
    private final BookingSlotAllocationRepository allocationRepository;
    private final VenueAllocationRepository venueAllocationRepository;
    private final AllocationEligibilityRepository allocationEligibilityRepository;
    private final AllocationScheduleRepository scheduleRepository;
    private final StudentBookingRepository studentBookingRepository;
    private final BookingSlotGenerator slotGenerator;
    private final CourseRepository courseRepository;
    private final CourseLevelRepository levelRepository;
    private final AssessmentRepository assessmentRepository;

    /**
     * List all booking slots with optional filtering.
     * Returns enriched slot data including eligibility info and booking counts.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAllSlots(Long assessmentId, Integer courseId, String status) {
        List<BookingSlot> slots;

        if (assessmentId != null) {
            slots = slotRepository.findByAssessmentId(assessmentId);
        } else if (courseId != null) {
            slots = slotRepository.findByCourseId(courseId);
        } else {
            slots = slotRepository.findAll();
        }

        // Filter by status if provided
        if (status != null && !status.isEmpty()) {
            try {
                BookingSlot.SlotStatus targetStatus = BookingSlot.SlotStatus.valueOf(status);
                slots = slots.stream()
                        .filter(s -> s.getStatus() == targetStatus)
                        .collect(Collectors.toList());
            } catch (IllegalArgumentException ignored) {
                // Invalid status, return all
            }
        }

        return slots.stream().map(this::enrichSlotData).collect(Collectors.toList());
    }

    /**
     * Get detailed information about a specific booking slot.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getSlotDetails(Long slotId) {
        BookingSlot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking slot not found"));
        return enrichSlotData(slot);
    }

    /**
     * Create a new booking slot directly (admin override).
     * This allows admins to create individual slots without going through schedule generation.
     */
    @Transactional
    public Map<String, Object> createSlot(Map<String, Object> request) {
        LocalDateTime startDateTime = getRequiredDateTime(request, "startDateTime");
        Integer durationMinutes = getRequiredInt(request, "durationMinutes");
        List<Long> allocationIds = parseAllocationIds(request);
        List<Map<String, Object>> eligibilities = parseEligibilities(request);
        Integer maxCapacity = getRequiredInt(request, "maxCapacity");
        LocalDateTime opensAt = getOptionalDateTime(request, "opensAt");
        LocalDateTime closesAt = getOptionalDateTime(request, "closesAt");

        // Calculate end time server-side
        LocalDateTime endDateTime = startDateTime.plusMinutes(durationMinutes);

        // Validate timing
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        if (startDateTime.isBefore(now)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Slot start time must be in the future");
        }
        if (durationMinutes < 15) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Slot duration must be at least 15 minutes");
        }
        // The Slot Date's venue window must never spill past midnight — a wrapping
        // end time would compare against the wrong date for Open At / expiry.
        if (!startDateTime.toLocalDate().equals(endDateTime.toLocalDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Slot window must not cross midnight: it must start and end on the same date");
        }

        // Booking Availability (Open At). Blank = open immediately (now), never null —
        // booking_slots.opens_at is NOT NULL and a null here would 500 on insert.
        LocalDateTime effectiveOpensAt = opensAt != null ? opensAt : now;
        validateBookingWindow(effectiveOpensAt, closesAt, startDateTime, endDateTime);

        // Venue side: the slot must sit inside the selected allocations' operating
        // hours and its capacity must fit within their aggregate pool. This keeps
        // Open At, Slot Date and Venue Time strictly separate but mutually consistent.
        if (allocationIds == null || allocationIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Select at least one venue allocation for the slot");
        }
        int aggregateCapacity = validateSlotAgainstAllocations(startDateTime, endDateTime, allocationIds);
        if (maxCapacity < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Max capacity must be at least 1");
        }
        if (maxCapacity > aggregateCapacity) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Slot capacity (" + maxCapacity + ") exceeds the combined capacity of the selected "
                    + "venue allocations (" + aggregateCapacity + ")");
        }

        // Check for overlapping slots
        Optional<BookingSlot> existing = slotRepository
                .findByStartDateTimeAndEndDateTimeAndDurationMinutes(startDateTime, endDateTime, durationMinutes);
        if (existing.isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A booking slot already exists for this time range");
        }

        BookingSlot slot = BookingSlot.builder()
                .startDateTime(startDateTime)
                .endDateTime(endDateTime)
                .durationMinutes(durationMinutes)
                .maxCapacity(maxCapacity)
                .bookedCount(0)
                .opensAt(effectiveOpensAt)
                .closesAt(closesAt)
                .status(BookingSlot.SlotStatus.ACTIVE)
                .createdAt(now)
                .build();

        slot = slotRepository.save(slot);
        bindSlotContext(slot, allocationIds, eligibilities);
        log.info("Admin created booking slot {}", slot.getSlotId());

        return enrichSlotData(slot);
    }

    /**
     * Update a booking slot's configuration.
     */
    @Transactional
    public Map<String, Object> updateSlot(Long slotId, Map<String, Object> request) {
        BookingSlot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking slot not found"));

        if (slot.getStatus() == BookingSlot.SlotStatus.EXPIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot edit an expired booking slot");
        }

        if (slot.getBookedCount() > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot edit a booking slot that already has bookings");
        }

        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();

        // Update duration if provided
        if (request.containsKey("durationMinutes")) {
            Integer newDuration = getRequiredInt(request, "durationMinutes");
            if (newDuration < 15) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Slot duration must be at least 15 minutes");
            }
            slot.setDurationMinutes(newDuration);
            // Recalculate end time
            slot.setEndDateTime(slot.getStartDateTime().plusMinutes(newDuration));
        }

        // Update start time if provided
        if (request.containsKey("startDateTime")) {
            LocalDateTime newStart = getRequiredDateTime(request, "startDateTime");
            if (newStart.isBefore(now)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Slot start time must be in the future");
            }
            slot.setStartDateTime(newStart);
            slot.setEndDateTime(newStart.plusMinutes(slot.getDurationMinutes()));
        }

        // Update maxCapacity if provided
        if (request.containsKey("maxCapacity")) {
            Integer newCapacity = getRequiredInt(request, "maxCapacity");
            if (newCapacity < 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Max capacity must be at least 1");
            }
            slot.setMaxCapacity(newCapacity);
        }

        // Update opens_at if provided. Blank/null means "open immediately" — map it to
        // now instead of null (booking_slots.opens_at is NOT NULL; writing null here
        // used to 500 on insert). The Slot Date itself is never touched by this field.
        if (request.containsKey("opensAt")) {
            LocalDateTime newOpensAt = getOptionalDateTime(request, "opensAt");
            slot.setOpensAt(newOpensAt != null ? newOpensAt : now);
        }

        // Update closes_at if provided
        if (request.containsKey("closesAt")) {
            slot.setClosesAt(getOptionalDateTime(request, "closesAt"));
        }

        // Update status if provided
        if (request.containsKey("status")) {
            String statusStr = (String) request.get("status");
            if (statusStr == null || statusStr.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "A 'status' value is required when the status field is present");
            }
            try {
                BookingSlot.SlotStatus newStatus = BookingSlot.SlotStatus.valueOf(statusStr);
                slot.setStatus(newStatus);
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status: " + statusStr);
            }
        }

        // Rebind venue allocations / eligibilities when the admin provides them.
        // Slot has no bookings (guarded above), so the slot→allocation and
        // slot→eligibility rows can be safely replaced. The slot-level capacity
        // remains the explicit admin value; venue allocation capacity is a
        // separate internal capacity pool.
        List<Long> allocationIds = parseAllocationIds(request);
        List<Map<String, Object>> eligibilities = parseEligibilities(request);

        // Validate the FINAL state against the venue and booking rules. The window may
        // have changed (start/duration), the Open At may have changed, and the selected
        // allocations may have changed — all three are checked together so an update can
        // never leave an inconsistent or dead slot behind.
        LocalDateTime start = slot.getStartDateTime();
        LocalDateTime end = slot.getEndDateTime();
        if (!start.toLocalDate().equals(end.toLocalDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Slot window must not cross midnight: it must start and end on the same date");
        }
        validateBookingWindow(slot.getOpensAt(), slot.getClosesAt(), start, end);

        // Effective allocations = the newly selected ones, else the slot's current bindings.
        List<Long> effectiveAllocationIds = allocationIds != null
                ? allocationIds
                : allocationRepository.findBySlot_SlotIdOrderByPriorityAsc(slotId).stream()
                        .map(a -> a.getAllocation().getAllocationId())
                        .collect(Collectors.toList());
        if (effectiveAllocationIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Select at least one venue allocation for the slot");
        }
        int aggregateCapacity = validateSlotAgainstAllocations(start, end, effectiveAllocationIds);
        int slotCapacity = slot.getMaxCapacity() != null ? slot.getMaxCapacity() : 0;
        if (slotCapacity < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Max capacity must be at least 1");
        }
        if (slotCapacity > aggregateCapacity) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Slot capacity (" + slotCapacity + ") exceeds the combined capacity of the selected "
                    + "venue allocations (" + aggregateCapacity + ")");
        }

        if (allocationIds != null) {
            allocationRepository.deleteBySlot_SlotId(slotId);
            eligibilityRepository.deleteBySlot_SlotId(slotId);
            bindSlotContext(slot, allocationIds, eligibilities);
        }

        // Unique-window guard (mirrors createSlot): the unique index
        // uq_booking_slot_window enforces one slot per (start, end, duration) — a
        // collision here must surface as a clean 409, not a constraint violation.
        Optional<BookingSlot> collision = slotRepository
                .findByStartDateTimeAndEndDateTimeAndDurationMinutes(
                        slot.getStartDateTime(), slot.getEndDateTime(), slot.getDurationMinutes());
        if (collision.isPresent() && !collision.get().getSlotId().equals(slot.getSlotId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A booking slot already exists for this time range");
        }

        slot.setUpdatedAt(now);
        slot = slotRepository.save(slot);
        log.info("Admin updated booking slot {}", slotId);

        return enrichSlotData(slot);
    }

    /**
     * Delete a booking slot.
     *
     * <p>An EXPIRED slot (its time window has fully passed) may be deleted even
     * when bookings still reference it — those bookings are stale and removed
     * first in FK-safe order (NO ACTION FKs → delete student_bookings before
     * the slot). This lets the auto-cleanup sweep and an admin delete an expired
     * slot without having to manually cancel/expire each booking first. A
     * non-expired slot with active bookings is still protected.
     */
    @Transactional
    public void deleteSlot(Long slotId) {
        BookingSlot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking slot not found"));

        boolean expired = slot.getStatus() == BookingSlot.SlotStatus.EXPIRED
                || (slot.getEndDateTime() != null
                    && slot.getEndDateTime().isBefore(AssessmentSlotTimeUtil.nowDateTime()));

        // A non-expired slot with active bookings must not be deleted.
        if (!expired && slot.getBookedCount() > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot delete a booking slot with active bookings. Cancel or expire the bookings first.");
        }

        // EXPIRED slot → its bookings are stale; remove them before the slot
        // (child table FKs to booking_slots are NO ACTION).
        if (expired) {
            studentBookingRepository.deleteBySlot_SlotId(slotId);
        }

        // Delete related eligibilities and allocations
        eligibilityRepository.deleteBySlot_SlotId(slotId);
        allocationRepository.deleteBySlot_SlotId(slotId);

        slotRepository.delete(slot);
        log.info("Admin deleted booking slot {}", slotId);
    }

    /**
     * Bulk generate slots from allocation schedules.
     * Delegates to the centralized BookingSlotGenerator and reports per-Slot-Date
     * counts, re-synced windows and Open At warnings so the admin can verify every
     * generated slot's Booking Availability against its Slot Date.
     *
     * @param allocationId specific allocation, or null for all allocations
     * @param selectedDates specific dates to generate for, or null for all scheduled dates
     */
    @Transactional
    public Map<String, Object> bulkGenerateSlots(Long allocationId, List<java.time.LocalDate> selectedDates) {
        BookingSlotGenerator.GenerationResult result = allocationId != null
                ? slotGenerator.generateSlotsForAllocationDetailed(allocationId, selectedDates)
                : slotGenerator.generateAllSlotsDetailed(selectedDates);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("message", allocationId != null
                ? "Slots generated successfully"
                : "Slots generated successfully for all allocations");
        if (allocationId != null) {
            response.put("allocationId", allocationId);
        }
        response.put("totalGenerated", result.getTotalGenerated());
        response.put("totalSynced", result.getTotalSynced());
        response.put("totalSkipped", result.getTotalSkipped());
        response.put("generatedByDate", result.getGeneratedByDate());
        response.put("warnings", result.getWarnings());
        return response;
    }

    /**
     * Get booking statistics for the dashboard.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getBookingStats() {
        long totalSlots = slotRepository.count();
        long activeSlots = slotRepository.countByStatus(BookingSlot.SlotStatus.ACTIVE);
        long totalBookings = studentBookingRepository.count();
        long activeBookings = studentBookingRepository.countByStatusIn(
                List.of(StudentBooking.BookingStatus.BOOKED, StudentBooking.BookingStatus.CONFIRMED,
                        StudentBooking.BookingStatus.CHECKED_IN, StudentBooking.BookingStatus.IN_PROGRESS));

        return Map.of(
                "totalSlots", totalSlots,
                "activeSlots", activeSlots,
                "totalBookings", totalBookings,
                "activeBookings", activeBookings
        );
    }

    // ─── Helper Methods ─────────────────────────────────────────────

    private Map<String, Object> enrichSlotData(BookingSlot slot) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("slotId", slot.getSlotId());
        data.put("startDateTime", slot.getStartDateTime());
        data.put("endDateTime", slot.getEndDateTime());
        data.put("durationMinutes", slot.getDurationMinutes());
        data.put("maxCapacity", slot.getMaxCapacity());
        data.put("bookedCount", slot.getBookedCount());
        data.put("remainingCapacity", slot.getRemainingCapacity());
        data.put("opensAt", slot.getOpensAt());
        data.put("closesAt", slot.getClosesAt());
        data.put("status", slot.getStatus().name());
        data.put("createdAt", slot.getCreatedAt());

        // Enrich eligibility info
        try {
            List<BookingSlotEligibility> eligibilities = eligibilityRepository.findBySlot_SlotId(slot.getSlotId());
            List<Map<String, Object>> eligData = eligibilities.stream().map(el -> {
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("eligibilityId", el.getEligibilityId());
                if (el.getCourse() != null) {
                    e.put("courseId", el.getCourse().getCourseId());
                    e.put("courseTitle", el.getCourse().getTitle());
                }
                if (el.getLevel() != null) {
                    e.put("levelId", el.getLevel().getLevelId());
                    e.put("levelNumber", el.getLevel().getLevelNumber());
                }
                if (el.getAssessment() != null) {
                    e.put("assessmentId", el.getAssessment().getAssessmentId());
                    e.put("assessmentTitle", el.getAssessment().getTitle());
                }
                return e;
            }).collect(Collectors.toList());
            data.put("eligibilities", eligData);
        } catch (Exception e) {
            log.warn("Failed to enrich eligibilities for slot {}: {}", slot.getSlotId(), e.getMessage());
        }

        // Enrich venue allocation info
        try {
            List<BookingSlotAllocation> allocations = allocationRepository.findBySlot_SlotIdOrderByPriorityAsc(slot.getSlotId());
            List<Map<String, Object>> allocData = allocations.stream().map(a -> {
                Map<String, Object> alloc = new LinkedHashMap<>();
                alloc.put("allocationId", a.getAllocation().getAllocationId());
                alloc.put("capacity", a.getAllocationCapacity());
                alloc.put("priority", a.getPriority());
                if (a.getAllocation().getVenue() != null) {
                    Map<String, Object> venue = new LinkedHashMap<>();
                    venue.put("venueId", a.getAllocation().getVenue().getVenueId());
                    venue.put("name", a.getAllocation().getVenue().getName());
                    venue.put("physicalCapacity", a.getAllocation().getVenue().getPhysicalCapacity());
                    alloc.put("venue", venue);
                }
                return alloc;
            }).collect(Collectors.toList());
            data.put("venueAllocations", allocData);
        } catch (Exception e) {
            log.warn("Failed to enrich venue allocations for slot {}: {}", slot.getSlotId(), e.getMessage());
        }

        return data;
    }


    private Integer getRequiredInt(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key + " is required");
        if (val instanceof Number) return ((Number) val).intValue();
        try { return Integer.parseInt(val.toString()); }
        catch (NumberFormatException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key + " must be a number"); }
    }

    private LocalDateTime getRequiredDateTime(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key + " is required");
        String s = val.toString().trim();
        if (s.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key + " is required");
        try { return LocalDateTime.parse(s); }
        catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    key + " must be a valid date & time (yyyy-MM-ddTHH:mm)");
        }
    }

    /**
     * Strict optional datetime: blank/null → null (caller decides the default),
     * but a MALFORMED value is a 400 — never silently swallowed into null (a
     * silently-null opensAt used to hit the NOT NULL column and 500).
     */
    private LocalDateTime getOptionalDateTime(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val == null || val.toString().trim().isEmpty()) return null;
        String s = val.toString().trim();
        try { return LocalDateTime.parse(s); }
        catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    key + " must be a valid date & time (yyyy-MM-ddTHH:mm)");
        }
    }

    /**
     * Booking Availability rules (spec §4):
     * - Open At is mandatory and must be strictly BEFORE the slot start — otherwise
     *   the slot could never be booked (dead slot).
     * - Booking Closes At, when set, must be AFTER Open At (the booking window may
     *   cross dates — it is compared as datetimes, never date-only).
     * The Slot Date / venue time window and the assessment duration are untouched.
     */
    private void validateBookingWindow(LocalDateTime opensAt, LocalDateTime closesAt,
            LocalDateTime startDateTime, LocalDateTime endDateTime) {
        if (opensAt == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Open At is required (date and time). Leave it empty only to open the slot immediately.");
        }
        if (!opensAt.isBefore(startDateTime)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Open At (" + opensAt + ") must be before the slot start ("
                    + startDateTime + "). Open At controls when students can start booking — it must never "
                    + "be at or after the assessment start.");
        }
        if (closesAt != null) {
            if (!closesAt.isAfter(opensAt)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Booking Closes At (" + closesAt + ") must be after Open At (" + opensAt + ")");
            }
            if (closesAt.isBefore(endDateTime)) {
                log.info("Slot booking closes at {} before the slot ends at {} (booking window set early on purpose)",
                        closesAt, endDateTime);
            }
        }
    }

    /**
     * Venue validation: the slot window must lie inside the operating hours of EVERY
     * selected allocation's enabled schedule (and not cross midnight), and the
     * allocations must be enabled. Returns the combined capacity pool.
     *
     * <p>An allocation with no enabled schedule has no configured operating hours,
     * so it imposes no time constraint (matches the generator, which only groups
     * schedules that exist).
     */
    private int validateSlotAgainstAllocations(LocalDateTime startDateTime, LocalDateTime endDateTime,
            List<Long> allocationIds) {
        int aggregate = 0;
        List<String> venueNames = new ArrayList<>();

        for (Long allocationId : new LinkedHashSet<>(allocationIds)) {
            VenueAllocation allocation = venueAllocationRepository.findById(allocationId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Venue allocation not found: " + allocationId));

            if (!allocation.getEnabled()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Venue allocation " + allocationId + " is disabled and cannot host this slot");
            }

            aggregate += allocation.getCapacity() != null ? allocation.getCapacity() : 0;
            String venueLabel = allocation.getVenue() != null
                    ? allocation.getVenue().getName() + " / allocation " + allocationId
                    : "allocation " + allocationId;
            venueNames.add(venueLabel);

            List<AllocationSchedule> schedules = scheduleRepository
                    .findByAllocation_AllocationIdAndEnabledTrue(allocationId);
            if (schedules.isEmpty()) continue;

            boolean insideAnySchedule = schedules.stream()
                    .anyMatch(s -> isInsideScheduleHours(s, startDateTime, endDateTime));
            if (!insideAnySchedule) {
                StringBuilder hours = new StringBuilder();
                for (AllocationSchedule s : schedules) {
                    if (hours.length() > 0) hours.append(" or ");
                    hours.append(s.getDailyStartTime()).append(" – ").append(s.getDailyEndTime());
                    if (s.getStartDate() != null && s.getEndDate() != null) {
                        hours.append(" on ").append(s.getStartDate()).append(" – ").append(s.getEndDate());
                    }
                }
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Slot window " + startDateTime.toLocalTime() + " – " + endDateTime.toLocalTime()
                        + " (" + startDateTime.toLocalDate() + ") is outside the venue operating hours of "
                        + venueLabel + " (" + hours + ")");
            }
        }

        if (aggregate <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The selected venue allocations have no capacity");
        }
        return aggregate;
    }

    /** Is [start, end] fully within the schedule's daily window on a date it covers? */
    private boolean isInsideScheduleHours(AllocationSchedule schedule, LocalDateTime start, LocalDateTime end) {
        if (schedule.getStartDate() != null && start.toLocalDate().isBefore(schedule.getStartDate())) {
            return false;
        }
        if (schedule.getEndDate() != null && start.toLocalDate().isAfter(schedule.getEndDate())) {
            return false;
        }
        if (schedule.getDailyStartTime() == null || schedule.getDailyEndTime() == null) {
            return true;
        }
        return !start.toLocalTime().isBefore(schedule.getDailyStartTime())
                && !end.toLocalTime().isAfter(schedule.getDailyEndTime());
    }

    /**
     * Parse the admin-provided venue-allocation ids. Returns null when the key is
     * absent (meaning "leave existing bindings untouched / create unbound").
     */
    private List<Long> parseAllocationIds(Map<String, Object> request) {
        Object raw = request.get("allocationIds");
        if (raw == null) return null;
        if (!(raw instanceof Collection<?>)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "allocationIds must be a list");
        }
        List<Long> ids = new ArrayList<>();
        for (Object o : (Collection<?>) raw) {
            if (o instanceof Number) {
                ids.add(((Number) o).longValue());
            } else {
                try { ids.add(Long.parseLong(o.toString())); }
                catch (NumberFormatException e) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "allocationIds must be numbers");
                }
            }
        }
        return ids;
    }

    /**
     * Parse the admin-provided eligibility rows
     * [{courseId, levelId, assessmentId}, ...]. Returns null when absent.
     */
    private List<Map<String, Object>> parseEligibilities(Map<String, Object> request) {
        Object raw = request.get("eligibilities");
        if (raw == null) return null;
        if (!(raw instanceof Collection<?>)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "eligibilities must be a list");
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (Object o : (Collection<?>) raw) {
            if (o instanceof Map<?, ?>) {
                Map<String, Object> m = new LinkedHashMap<>();
                ((Map<?, ?>) o).forEach((k, v) -> m.put(String.valueOf(k), v));
                list.add(m);
            }
        }
        return list;
    }

    /**
     * Persist the slot→venue-allocation and slot→eligibility mappings.
     * Allocation mappings make the slot bookable (BookingEngine's per-allocation
     * lane gate reads them); when no explicit eligibility rows are provided they
     * are derived from the selected allocations' AllocationEligibility rows —
     * mirroring the generator — so the slot is offered to the same
     * courses/levels/assessments the allocation already covers.
     */
    private void bindSlotContext(BookingSlot slot, List<Long> allocationIds, List<Map<String, Object>> eligibilities) {
        if (allocationIds == null || allocationIds.isEmpty()) return;

        for (Long allocationId : new LinkedHashSet<>(allocationIds)) {
            VenueAllocation allocation = venueAllocationRepository.findById(allocationId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                            "Venue allocation not found: " + allocationId));
            allocationRepository.save(BookingSlotAllocation.builder()
                    .slot(slot)
                    .allocation(allocation)
                    .allocationCapacity(allocation.getCapacity())
                    .priority(allocation.getPriority())
                    .build());
        }

        List<Map<String, Object>> effective = eligibilities != null
                ? eligibilities
                : allocationEligibilitiesToRows(allocationIds);

        Set<String> seenKeys = new HashSet<>();
        for (Map<String, Object> el : effective) {
            Integer courseId = optionalIntVal(el, "courseId");
            Long levelId = optionalLongVal(el, "levelId");
            Long assessmentId = optionalLongVal(el, "assessmentId");

            String key = courseId + "|" + levelId + "|" + assessmentId;
            if (!seenKeys.add(key)) continue;

            Course course = null;
            if (courseId != null) {
                course = courseRepository.findById(courseId).orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.BAD_REQUEST, "Course not found: " + courseId));
            }
            CourseLevel level = null;
            if (levelId != null) {
                level = levelRepository.findById(levelId).orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.BAD_REQUEST, "Level not found: " + levelId));
            }
            Assessment assessment = null;
            if (assessmentId != null) {
                assessment = assessmentRepository.findById(assessmentId).orElseThrow(() ->
                        new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assessment not found: " + assessmentId));
            }

            eligibilityRepository.save(BookingSlotEligibility.builder()
                    .slot(slot)
                    .course(course)
                    .level(level)
                    .assessment(assessment)
                    .build());
        }
    }

    /** Flatten the selected allocations' AllocationEligibility rows into eligibility payloads, deduplicated. */
    private List<Map<String, Object>> allocationEligibilitiesToRows(List<Long> allocationIds) {
        Map<String, Map<String, Object>> dedup = new LinkedHashMap<>();
        for (Long allocationId : new LinkedHashSet<>(allocationIds)) {
            for (AllocationEligibility elig : allocationEligibilityRepository.findByAllocation_AllocationId(allocationId)) {
                Map<String, Object> m = new LinkedHashMap<>();
                if (elig.getCourse() != null) m.put("courseId", elig.getCourse().getCourseId());
                if (elig.getLevel() != null) m.put("levelId", elig.getLevel().getLevelId());
                if (elig.getAssessment() != null) m.put("assessmentId", elig.getAssessment().getAssessmentId());
                dedup.putIfAbsent(m.get("courseId") + "|" + m.get("levelId") + "|" + m.get("assessmentId"), m);
            }
        }
        return new ArrayList<>(dedup.values());
    }

    private Integer optionalIntVal(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val == null || val.toString().isEmpty()) return null;
        if (val instanceof Number) return ((Number) val).intValue();
        try { return Integer.parseInt(val.toString()); }
        catch (NumberFormatException e) { return null; }
    }

    private Long optionalLongVal(Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val == null || val.toString().isEmpty()) return null;
        if (val instanceof Number) return ((Number) val).longValue();
        try { return Long.parseLong(val.toString()); }
        catch (NumberFormatException e) { return null; }
    }
}
