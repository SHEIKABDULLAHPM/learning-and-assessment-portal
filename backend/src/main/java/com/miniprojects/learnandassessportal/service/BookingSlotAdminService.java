package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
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
    private final UserRepository userRepository;
    private final LevelProgressionService levelProgressionService;
    private final com.miniprojects.learnandassessportal.repository.AssessmentAttendanceRepository attendanceRepository;
    private final ObjectProvider<TransactionTemplate> transactionTemplateProvider;

    /** Statuses that mean the seat is still held by a student — the same set
     *  BookingEngine treats as blocking for cancel/remove/move. */
    private static final Set<StudentBooking.BookingStatus> ACTIVE_BOOKING_STATUSES = EnumSet.of(
            StudentBooking.BookingStatus.BOOKED,
            StudentBooking.BookingStatus.CONFIRMED,
            StudentBooking.BookingStatus.CHECKED_IN,
            StudentBooking.BookingStatus.IN_PROGRESS);

    /**
     * List all booking slots with optional filtering.
     * Returns enriched slot data including eligibility info and booking counts.
     */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAllSlots(Long assessmentId, Integer courseId, String status) {
        List<BookingSlot> slots;

        // The status filter is resolved FIRST and applied in the database where
        // possible. Loading every slot and filtering in Java put the whole
        // booking_slots table on the request thread for a filtered listing.
        BookingSlot.SlotStatus requestedStatus = null;
        if (status != null && !status.isEmpty()) {
            try {
                requestedStatus = BookingSlot.SlotStatus.valueOf(status);
            } catch (IllegalArgumentException ignored) {
                // Invalid status -> return everything (unchanged behaviour)
                requestedStatus = null;
            }
        }
        final BookingSlot.SlotStatus targetStatus = requestedStatus;

        // ACTIVE/EXPIRED are TIME-derived (a slot whose end has passed is expired
        // even before the sweep stamps the column), so those two cannot be resolved
        // from the stored value alone: filtering ACTIVE in SQL would keep returning
        // past windows and filtering EXPIRED would miss them. Load the scope and
        // let the effective status below decide. CLOSED/ARCHIVED are not time-based
        // and stay database-filtered.
        boolean timeDerivedStatus = targetStatus == BookingSlot.SlotStatus.ACTIVE
                || targetStatus == BookingSlot.SlotStatus.EXPIRED;

        if (assessmentId != null) {
            slots = slotRepository.findByAssessmentId(assessmentId);
        } else if (courseId != null) {
            slots = slotRepository.findByCourseId(courseId);
        } else if (targetStatus != null && !timeDerivedStatus) {
            slots = slotRepository.findByStatus(targetStatus);
        } else {
            slots = slotRepository.findAll();
        }

        // The filter is applied on the EFFECTIVE status (see enrichSlotData), so a
        // past slot is never listed as Active and still shows under Expired even
        // when the expiry sweep has not run yet.
        return slots.stream()
                .map(this::enrichSlotData)
                .filter(row -> targetStatus == null || targetStatus.name().equals(row.get("status")))
                .collect(Collectors.toList());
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
        // Truncated to seconds: the availability read (`opensAt <= now`) and the booking
        // gate (`opensAt.isAfter(now)`) compare against a fresh now, so storing nanos
        // would leave the slot "not yet open" for the rest of its creation second —
        // an admin-create followed by an immediate student view/book would spuriously
        // report no slots. Second precision is the finest Open At granularity that matters.
        LocalDateTime effectiveOpensAt = opensAt != null ? opensAt : now.withNano(0);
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

        BookingSlot.BookingSlotBuilder slotBuilder = BookingSlot.builder()
                .startDateTime(startDateTime)
                .endDateTime(endDateTime)
                .durationMinutes(durationMinutes)
                .maxCapacity(maxCapacity)
                .bookedCount(0)
                .opensAt(effectiveOpensAt)
                .closesAt(closesAt)
                .status(BookingSlot.SlotStatus.ACTIVE)
                .createdAt(now);

        if (request.containsKey("instructorId")) {
            Object instVal = request.get("instructorId");
            if (instVal != null && !instVal.toString().trim().isEmpty()) {
                Integer instructorId = instVal instanceof Number ? ((Number) instVal).intValue() : Integer.parseInt(instVal.toString().trim());
                User instructor = userRepository.findById(instructorId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Instructor not found: " + instructorId));
                if (instructor.getRole() != User.Role.INSTRUCTOR && instructor.getRole() != User.Role.ADMIN) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assigned user must have INSTRUCTOR or ADMIN role");
                }
                slotBuilder.instructor(instructor);
            }
        }

        BookingSlot slot = slotBuilder.build();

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

        // Allow instructor assignment / reassignment even if the slot has bookings.
        // Structural modifications (times, duration, capacity, allocations) are forbidden if booked.
        boolean hasStructuralChanges = request.containsKey("durationMinutes")
                || request.containsKey("startDateTime")
                || request.containsKey("maxCapacity")
                || request.containsKey("allocations")
                || request.containsKey("allocationIds");

        if (hasStructuralChanges && slot.getBookedCount() > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot edit a booking slot configuration that already has bookings");
        }

        if (request.containsKey("instructorId")) {
            Object instVal = request.get("instructorId");
            if (instVal != null && !instVal.toString().trim().isEmpty()) {
                Integer instructorId = instVal instanceof Number ? ((Number) instVal).intValue() : Integer.parseInt(instVal.toString().trim());
                User instructor = userRepository.findById(instructorId)
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Instructor not found: " + instructorId));
                if (instructor.getRole() != User.Role.INSTRUCTOR && instructor.getRole() != User.Role.ADMIN) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assigned user must have INSTRUCTOR or ADMIN role");
                }
                slot.setInstructor(instructor);
            } else {
                slot.setInstructor(null);
            }
        }

        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();

        if (slot.getBookedCount() > 0 && !hasStructuralChanges) {
            if (request.containsKey("opensAt")) {
                LocalDateTime newOpensAt = getOptionalDateTime(request, "opensAt");
                slot.setOpensAt(newOpensAt != null ? newOpensAt : now.withNano(0));
            }
            if (request.containsKey("closesAt")) {
                slot.setClosesAt(getOptionalDateTime(request, "closesAt"));
            }
            if (request.containsKey("status")) {
                String statusStr = request.get("status") instanceof String ? (String) request.get("status") : null;
                if (statusStr == null || statusStr.isBlank()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "A 'status' value is required when the status field is present");
                }
                try {
                    slot.setStatus(BookingSlot.SlotStatus.valueOf(statusStr));
                } catch (IllegalArgumentException e) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status: " + statusStr);
                }
            }
            validateBookingWindow(slot.getOpensAt(), slot.getClosesAt(), slot.getStartDateTime(), slot.getEndDateTime());
            slot.setUpdatedAt(now);
            slot = slotRepository.save(slot);
            log.info("Admin updated non-structural fields on booked slot {}", slotId);
            return enrichSlotData(slot);
        }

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
        // Truncated to seconds (see createSlot): nanos would keep the slot "not yet
        // open" until its creation second rolls over.
        if (request.containsKey("opensAt")) {
            LocalDateTime newOpensAt = getOptionalDateTime(request, "opensAt");
            slot.setOpensAt(newOpensAt != null ? newOpensAt : now.withNano(0));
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
     * Dedicated instructor assignment / reassignment endpoint.
     */
    @Transactional
    public Map<String, Object> assignInstructor(Long slotId, Integer instructorId) {
        BookingSlot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking slot not found"));
        if (slot.getStatus() == BookingSlot.SlotStatus.EXPIRED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot assign instructor to an expired booking slot");
        }
        if (instructorId != null) {
            User instructor = userRepository.findById(instructorId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Instructor not found: " + instructorId));
            if (instructor.getRole() != User.Role.INSTRUCTOR && instructor.getRole() != User.Role.ADMIN) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assigned user must have INSTRUCTOR or ADMIN role");
            }
            slot.setInstructor(instructor);
        } else {
            slot.setInstructor(null);
        }
        slot.setUpdatedAt(AssessmentSlotTimeUtil.nowDateTime());
        slot = slotRepository.save(slot);
        log.info("Admin assigned instructor {} to booking slot {}", instructorId, slotId);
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
     *
     * <p>The guard reads the REAL booking rows rather than the slot's
     * {@code bookedCount}: a stale counter could otherwise let the delete reach a
     * slot still holding bookings, and the NO ACTION FK would then surface as a
     * raw 500.
     *
     * <p>Everything is read through scalar projections and deleted with bulk JPQL —
     * the same discipline {@code BookingEngine.cleanupExpiredSlots} documents. A
     * managed {@code BookingSlot}/{@code StudentBooking} left in the persistence
     * context while a {@code @Modifying} delete orphans its row makes the final
     * flush throw {@code TransientObjectException} ("persistent instance references
     * an unsaved transient instance of BookingSlot"), which is what a plain
     * {@code findById + remove()} mix produced here.
     *
     * <p>Deleting the seat must also roll the student's level back to ELIGIBLE, so
     * every affected (student, level) pair is reconciled AFTER this transaction
     * commits — otherwise a cancelled/expired seat leaves {@code assessment_status}
     * = BOOKED and the student stays locked out of re-booking. Post-commit matters:
     * reconciling inside the method could flip BOOKED to ELIGIBLE while the delete
     * itself rolls back, handing the student a seat that still exists.
     */
    @Transactional
    public void deleteSlot(Long slotId) {
        List<Object[]> slotFacts = slotRepository.findSlotFacts(slotId);
        if (slotFacts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking slot not found");
        }
        BookingSlot.SlotStatus status = (BookingSlot.SlotStatus) slotFacts.get(0)[0];
        LocalDateTime endDateTime = (LocalDateTime) slotFacts.get(0)[1];

        boolean expired = status == BookingSlot.SlotStatus.EXPIRED
                || (endDateTime != null && endDateTime.isBefore(AssessmentSlotTimeUtil.nowDateTime()));

        // Every seat this slot holds, active or not — the 409 must be decided by
        // rows, not by the possibly-stale bookedCount column.
        List<Object[]> bookingFacts = studentBookingRepository.findSlotBookingFacts(slotId);
        boolean hasActiveBooking = bookingFacts.stream()
                .anyMatch(f -> f[0] instanceof StudentBooking.BookingStatus st
                        && ACTIVE_BOOKING_STATUSES.contains(st));

        // A non-expired slot with active bookings must not be deleted.
        if (!expired && hasActiveBooking) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot delete a booking slot with active bookings. Cancel or expire the bookings first.");
        }

        // Capture the progression pairs BEFORE the rows go, so the stale BOOKED
        // can be cleared for exactly the students whose seat is disappearing.
        Map<Integer, Long> affectedProgress = new LinkedHashMap<>();
        for (Object[] fact : bookingFacts) {
            if (fact[1] instanceof Integer studentId) {
                affectedProgress.put(studentId, fact[2] instanceof Long levelId ? levelId : null);
            }
        }

        // Clean up transient attendance records for this slot if any exist
        if (this.attendanceRepository != null) {
            this.attendanceRepository.deleteBySlot_SlotId(slotId);
        }

        // Slot (or its stale bookings) are going away; remove children first
        // (child table FKs to booking_slots are NO ACTION).
        if (!bookingFacts.isEmpty()) {
            studentBookingRepository.deleteBySlot_SlotId(slotId);
        }

        // Delete related eligibilities and allocations, then the slot itself — all bulk.
        eligibilityRepository.deleteBySlotIdBulk(slotId);
        allocationRepository.deleteBySlotIdBulk(slotId);
        slotRepository.deleteSlotByIdBulk(slotId);
        log.info("Admin deleted booking slot {} ({} booking rows removed)",
                slotId, bookingFacts.size());

        reconcileAffectedProgressAfterCommit(affectedProgress);
    }

    /**
     * Bulk delete booking slots by status (EXPIRED, ACTIVE, CLOSED, ARCHIVED, ALL) or list of slot IDs.
     * Slots with active student bookings that are not expired are safely skipped.
     */
    @Transactional
    public Map<String, Object> bulkDeleteSlots(Map<String, Object> request) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request body is required");
        }

        List<Long> targetSlotIds = new ArrayList<>();

        if (request.containsKey("slotIds") && request.get("slotIds") instanceof List<?> rawList) {
            for (Object item : rawList) {
                if (item instanceof Number num) {
                    targetSlotIds.add(num.longValue());
                } else if (item instanceof String str && !str.trim().isEmpty()) {
                    try {
                        targetSlotIds.add(Long.parseLong(str.trim()));
                    } catch (NumberFormatException ignored) {}
                }
            }
        }

        String statusFilter = request.containsKey("status") && request.get("status") != null
                ? request.get("status").toString().trim().toUpperCase(Locale.ROOT)
                : null;

        if (targetSlotIds.isEmpty()) {
            if (statusFilter == null || statusFilter.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Either slotIds or status (EXPIRED, ACTIVE, CLOSED, ARCHIVED, ALL) must be provided");
            }

            List<BookingSlot> allSlots = slotRepository.findAll();
            for (BookingSlot slot : allSlots) {
                BookingSlot.SlotStatus eff = effectiveStatus(slot);
                if ("ALL".equals(statusFilter) || eff.name().equalsIgnoreCase(statusFilter)) {
                    targetSlotIds.add(slot.getSlotId());
                }
            }
        }

        if (targetSlotIds.isEmpty()) {
            return Map.of(
                    "deletedCount", 0,
                    "deletedSlotIds", List.of(),
                    "skippedCount", 0,
                    "skipped", List.of(),
                    "message", "No booking slots matched the criteria for deletion"
            );
        }

        List<Long> uniqueSlotIds = targetSlotIds.stream().distinct().toList();
        List<Long> deletedSlotIds = new ArrayList<>();
        List<Map<String, Object>> skipped = new ArrayList<>();
        Map<Integer, Long> allAffectedProgress = new LinkedHashMap<>();

        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();

        for (Long slotId : uniqueSlotIds) {
            List<Object[]> slotFacts = slotRepository.findSlotFacts(slotId);
            if (slotFacts.isEmpty()) {
                skipped.add(Map.of("slotId", slotId, "reason", "Slot not found"));
                continue;
            }
            BookingSlot.SlotStatus status = (BookingSlot.SlotStatus) slotFacts.get(0)[0];
            LocalDateTime endDateTime = (LocalDateTime) slotFacts.get(0)[1];

            boolean expired = status == BookingSlot.SlotStatus.EXPIRED
                    || (endDateTime != null && endDateTime.isBefore(now));

            List<Object[]> bookingFacts = studentBookingRepository.findSlotBookingFacts(slotId);
            boolean hasActiveBooking = bookingFacts.stream()
                    .anyMatch(f -> f[0] instanceof StudentBooking.BookingStatus st
                            && ACTIVE_BOOKING_STATUSES.contains(st));

            if (!expired && hasActiveBooking) {
                skipped.add(Map.of("slotId", slotId, "reason", "Slot has active student bookings"));
                continue;
            }

            for (Object[] fact : bookingFacts) {
                if (fact[1] instanceof Integer studentId) {
                    allAffectedProgress.put(studentId, fact[2] instanceof Long levelId ? levelId : null);
                }
            }

            if (this.attendanceRepository != null) {
                this.attendanceRepository.deleteBySlot_SlotId(slotId);
            }

            if (!bookingFacts.isEmpty()) {
                studentBookingRepository.deleteBySlot_SlotId(slotId);
            }

            eligibilityRepository.deleteBySlotIdBulk(slotId);
            allocationRepository.deleteBySlotIdBulk(slotId);
            slotRepository.deleteSlotByIdBulk(slotId);
            deletedSlotIds.add(slotId);
        }

        reconcileAffectedProgressAfterCommit(allAffectedProgress);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deletedCount", deletedSlotIds.size());
        result.put("deletedSlotIds", deletedSlotIds);
        result.put("skippedCount", skipped.size());
        result.put("skipped", skipped);

        String message;
        if (deletedSlotIds.isEmpty() && !skipped.isEmpty()) {
            message = "No slots could be deleted (" + skipped.get(0).get("reason") + ")";
        } else if (skipped.isEmpty()) {
            message = "Successfully deleted " + deletedSlotIds.size() + " booking slot(s)";
        } else {
            message = "Deleted " + deletedSlotIds.size() + " booking slot(s). " + skipped.size() + " slot(s) skipped.";
        }
        result.put("message", message);
        return result;
    }

    /**
     * Clear a stale BOOKED assessment status for every student whose seat was just
     * deleted — but only once the delete has actually committed.
     *
     * <p>Post-commit is the whole point: a reconciliation started while the delete
     * transaction is still open runs in its own transaction, so it commits even when
     * the delete then rolls back (a transient {@code BookingSlot} flush, a lost race).
     * That would flip {@code BOOKED → ELIGIBLE} for a seat that still exists and let
     * the student double-book it. Registered as an {@code afterCommit} callback, the
     * seats are provably gone before progression is touched. When no synchronization
     * is active (a caller outside a transaction, or a unit test), it runs immediately.
     */
    private void reconcileAffectedProgressAfterCommit(Map<Integer, Long> affectedProgress) {
        if (affectedProgress.isEmpty()) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            runReconcileInIsolatedTransaction(affectedProgress);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                runReconcileInIsolatedTransaction(affectedProgress);
            }
        });
    }

    /**
     * Runs the reconciliation in its OWN transaction, after the delete has committed.
     *
     * <p>{@code REQUIRES_NEW}: the callback executes while the finished transaction is
     * still flagged active on the thread, so a bare {@code @Transactional} call would
     * join it and its save would never be flushed. Best-effort: any failure is logged
     * and swallowed, leaving the stale {@code BOOKED} for the next reconcile caller
     * rather than failing the admin's successful delete — same contract as
     * {@code BookingEngine.reconcileLevelAfterCommit}.
     */
    private void runReconcileInIsolatedTransaction(Map<Integer, Long> affectedProgress) {
        try {
            TransactionTemplate isolated = new TransactionTemplate(
                    this.transactionTemplateProvider.getObject().getTransactionManager());
            isolated.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            isolated.executeWithoutResult(status -> {
                for (Map.Entry<Integer, Long> entry : affectedProgress.entrySet()) {
                    if (entry.getValue() == null) {
                        continue;
                    }
                    try {
                        this.levelProgressionService
                                .reconcileBookedAssessmentStatus(entry.getKey(), entry.getValue());
                    } catch (Exception ex) {
                        log.warn("Slot-delete progression reconcile failed for student {} level {}: {}",
                                entry.getKey(), entry.getValue(), ex.getMessage());
                    }
                }
            });
        } catch (Exception ex) {
            log.warn("Slot-delete progression reconcile could not run: {}", ex.getMessage());
        }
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
        return bulkGenerateSlots(allocationId, selectedDates, null, null);
    }

    /**
     * Bulk generate slots from allocation schedules with optional custom Booking Availability.
     *
     * @param allocationId specific allocation, or null for all allocations
     * @param selectedDates specific dates to generate for, or null for all scheduled dates
     * @param customOpensAt optional custom Booking Availability (Open At)
     * @param customClosesAt optional custom Booking Closes At
     */
    @Transactional
    public Map<String, Object> bulkGenerateSlots(Long allocationId, List<java.time.LocalDate> selectedDates,
            LocalDateTime customOpensAt, LocalDateTime customClosesAt) {
        if (customOpensAt != null && customClosesAt != null && !customClosesAt.isAfter(customOpensAt)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Booking Closes At (" + customClosesAt + ") must be after Open At (" + customOpensAt + ")");
        }
        LocalDateTime effectiveOpensAt = customOpensAt != null ? customOpensAt.withNano(0) : null;
        LocalDateTime effectiveClosesAt = customClosesAt != null ? customClosesAt.withNano(0) : null;

        BookingSlotGenerator.GenerationResult result = allocationId != null
                ? slotGenerator.generateSlotsForAllocationDetailed(allocationId, selectedDates, effectiveOpensAt, effectiveClosesAt)
                : slotGenerator.generateAllSlotsDetailed(selectedDates, effectiveOpensAt, effectiveClosesAt);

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
        if (effectiveOpensAt != null) {
            response.put("opensAt", effectiveOpensAt.toString());
        }
        if (effectiveClosesAt != null) {
            response.put("closesAt", effectiveClosesAt.toString());
        }
        return response;
    }

    /**
     * Get booking statistics for the dashboard.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getBookingStats() {
        long totalSlots = slotRepository.count();
        // "Active" means the slot can still be used: the derived status, not the
        // raw column (a past window may not have been swept to EXPIRED yet).
        long activeSlots = slotRepository.countByStatusAndEndDateTimeAfter(
                BookingSlot.SlotStatus.ACTIVE, AssessmentSlotTimeUtil.nowDateTime());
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

    /**
     * The status a slot must be treated as RIGHT NOW.
     *
     * <p>{@code BookingEngine.expireClosedSlots} persists ACTIVE → EXPIRED on a
     * timer, so between ticks a slot whose end time has passed would otherwise
     * still read as "Active". A time window that has fully passed is never
     * active, whatever the column says; only ACTIVE is derived (an admin who
     * explicitly set CLOSED/ARCHIVED keeps that status).
     */
    private BookingSlot.SlotStatus effectiveStatus(BookingSlot slot) {
        if (slot.getStatus() == BookingSlot.SlotStatus.ACTIVE) {
            LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
            if (slot.getEndDateTime() != null && !slot.getEndDateTime().isAfter(now)) {
                return BookingSlot.SlotStatus.EXPIRED;
            }
            if (slot.getStartDateTime() != null) {
                if (slot.getStartDateTime().toLocalDate().isBefore(now.toLocalDate())) {
                    return BookingSlot.SlotStatus.EXPIRED;
                }
                if (slot.getDurationMinutes() != null && slot.getDurationMinutes() > 0) {
                    LocalDateTime calcEnd = slot.getStartDateTime().plusMinutes(slot.getDurationMinutes());
                    if (!calcEnd.isAfter(now)) {
                        return BookingSlot.SlotStatus.EXPIRED;
                    }
                }
            }
        }
        return slot.getStatus();
    }

    private Map<String, Object> enrichSlotData(BookingSlot slot) {
        Map<String, Object> data = new LinkedHashMap<>();
        List<StudentBooking> bookings = studentBookingRepository.findBySlot_SlotId(slot.getSlotId());
        long activeBookingCount = bookings.stream()
                .filter(b -> ACTIVE_BOOKING_STATUSES.contains(b.getStatus()))
                .count();
        data.put("slotId", slot.getSlotId());
        data.put("startDateTime", slot.getStartDateTime());
        data.put("endDateTime", slot.getEndDateTime());
        data.put("durationMinutes", slot.getDurationMinutes());
        data.put("maxCapacity", slot.getMaxCapacity());
        data.put("bookedCount", activeBookingCount);
        data.put("remainingCapacity", Math.max(0,
                (slot.getMaxCapacity() == null ? 0 : slot.getMaxCapacity()) - activeBookingCount));
        data.put("opensAt", slot.getOpensAt());
        data.put("closesAt", slot.getClosesAt());
        data.put("status", effectiveStatus(slot).name());
        // A slot whose window has already passed can still carry ACTIVE in the
        // column for one sweep interval. Reporting the DERIVED status here means
        // every read surface (admin list, slot details, bookings page) shows
        // "Expired" the moment the end time passes — the sweep then persists it.
        data.put("storedStatus", slot.getStatus().name());
        data.put("createdAt", slot.getCreatedAt());
        data.put("instructorId", slot.getInstructor() != null ? slot.getInstructor().getUserId() : null);
        data.put("instructorName", slot.getInstructor() != null ? slot.getInstructor().getFullName() : null);
        data.put("instructorEmail", slot.getInstructor() != null ? slot.getInstructor().getEmail() : null);
        data.put("bookings", bookings.stream().map(this::bookingSummary).toList());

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

    private Map<String, Object> bookingSummary(StudentBooking booking) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("bookingId", booking.getBookingId());
        row.put("status", booking.getStatus() == null ? null : booking.getStatus().name());
        row.put("studentId", booking.getStudent() == null ? null : booking.getStudent().getUserId());
        row.put("studentName", booking.getStudent() == null ? null : booking.getStudent().getFullName());
        row.put("studentEmail", booking.getStudent() == null ? null : booking.getStudent().getEmail());
        row.put("assessmentId", booking.getAssessment() == null ? null : booking.getAssessment().getAssessmentId());
        row.put("assessmentTitle", booking.getAssessment() == null ? null : booking.getAssessment().getTitle());
        row.put("allocatedVenueName", booking.getAllocatedVenueName());
        row.put("bookedAt", booking.getBookedAt());
        row.put("updatedAt", booking.getUpdatedAt());
        return row;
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
            if (o == null) continue;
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
