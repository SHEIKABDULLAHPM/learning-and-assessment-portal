package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Centralized booking slot generator.
 *
 * Generates one BookingSlot per unique time window across ALL eligible
 * venues/allocation-schedules. This ensures students see each time window
 * only once, regardless of how many venues support it.
 *
 * Architecture:
 * 1. Admin defines AllocationSchedule (duration, daily time window, date range)
 *    on VenueAllocation
 * 2. This generator aggregates schedules across ALL allocations with the same
 *    duration and overlapping time windows
 * 3. Generates ONE BookingSlot per unique time window
 * 4. Maps the slot to all eligible VenueAllocations (via BookingSlotAllocation)
 * 5. Maps the slot to all eligible courses/levels/assessments (via BookingSlotEligibility)
 * 6. Computes maxCapacity as sum of eligible venue allocation capacities
 *
 * This replaces the per-allocation slot generation that created duplicate slots.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookingSlotGenerator {

    private final BookingSlotRepository slotRepository;
    private final BookingSlotAllocationRepository slotAllocationRepository;
    private final BookingSlotEligibilityRepository slotEligibilityRepository;
    private final AllocationEligibilityRepository allocationEligibilityRepository;
    private final AllocationScheduleRepository scheduleRepository;

    /**
     * Result of a generation run. Bulk Generate surfaces this verbatim so the admin
     * can verify WHAT was created (per Slot Date), what already existed, and which
     * windows were refused because the configured Open At would have produced a
     * dead slot (Open At not before the slot start).
     */
    @lombok.Getter
    public static class GenerationResult {
        /** Newly created slots. */
        private int totalGenerated;
        /** Windows that already existed and were only re-synced (capacity/allocation/eligibility). */
        private int totalSynced;
        /** Windows skipped because the configured Open At is not before the slot start. */
        private int totalSkipped;
        /** Newly created slots keyed by Slot Date (yyyy-MM-dd) — one entry per generated date. */
        private final Map<String, Integer> generatedByDate = new LinkedHashMap<>();
        /** Human-readable warnings (skipped windows, invalid configuration). */
        private final List<String> warnings = new ArrayList<>();

        void recordGenerated(LocalDate slotDate) {
            totalGenerated++;
            generatedByDate.merge(slotDate.toString(), 1, (a, b) -> a + b);
        }

        void recordSynced() {
            totalSynced++;
        }

        void recordSkipped(String warning) {
            totalSkipped++;
            warnings.add(warning);
        }

        void addWarning(String warning) {
            warnings.add(warning);
        }
    }

    /**
     * Generate BookingSlot entries for all active schedules across all allocations.
     * This is the centralized entry point for slot generation.
     *
     * @param selectedDates specific dates to generate for, or null for all scheduled dates
     * @return the number of unique time windows generated
     */
    @Transactional
    public int generateAllSlots() {
        return generateAllSlots(null);
    }

    @Transactional
    public int generateAllSlots(List<LocalDate> selectedDates) {
        return generateAllSlotsDetailed(selectedDates).getTotalGenerated();
    }

    /**
     * Detailed variant of {@link #generateAllSlots(List)} used by Bulk Generate:
     * reports per-Slot-Date counts, re-synced windows and Open At warnings.
     */
    @Transactional
    public GenerationResult generateAllSlotsDetailed(List<LocalDate> selectedDates) {
        return generateAllSlotsDetailed(selectedDates, null, null);
    }

    /**
     * Detailed variant used by Bulk Generate with optional custom Booking Availability.
     */
    @Transactional
    public GenerationResult generateAllSlotsDetailed(List<LocalDate> selectedDates,
            LocalDateTime customOpensAt, LocalDateTime customClosesAt) {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        LocalDate today = now.toLocalDate();

        // Get all active schedules
        List<AllocationSchedule> schedules = scheduleRepository.findByEnabledTrue();

        // Group schedules by their time window signature (duration + daily start + daily end)
        // and date range, to find overlapping windows across allocations
        Map<String, List<AllocationSchedule>> windowGroups = groupSchedulesByWindow(schedules, today);

        GenerationResult result = new GenerationResult();

        for (Map.Entry<String, List<AllocationSchedule>> entry : windowGroups.entrySet()) {
            List<AllocationSchedule> groupSchedules = entry.getValue();
            generateSlotsForWindowGroup(groupSchedules, now, today, selectedDates, result, customOpensAt, customClosesAt);
        }

        log.info("Generated {} unique time window slots across all allocations ({} skipped)",
                result.getTotalGenerated(), result.getTotalSkipped());

        // A run that produced nothing and had nothing to say about it is a silent
        // dead-end for the admin ("0 slot(s) generated" with no explanation). Surface
        // an explicit diagnostic so the Bulk Generate result panel is self-describing.
        if (result.getTotalGenerated() == 0 && result.getTotalSynced() == 0
                && result.getTotalSkipped() == 0 && result.getWarnings().isEmpty()) {
            result.addWarning(
                    "No booking slots were generated. Verify the schedules have an enabled allocation "
                            + "and either select one or more Slot Dates to generate for or configure a "
                            + "date-ranged schedule.");
        }
        return result;
    }

    /**
     * Generate slots for a specific allocation's schedules.
     * Used when admin creates a new schedule.
     */
    @Transactional
    public int generateSlotsForAllocation(Long allocationId) {
        return generateSlotsForAllocation(allocationId, null);
    }

    @Transactional
    public int generateSlotsForAllocation(Long allocationId, List<LocalDate> selectedDates) {
        return generateSlotsForAllocationDetailed(allocationId, selectedDates).getTotalGenerated();
    }

    /** Detailed variant used by the per-allocation regenerate action and Bulk Generate. */
    @Transactional
    public GenerationResult generateSlotsForAllocationDetailed(Long allocationId, List<LocalDate> selectedDates) {
        return generateSlotsForAllocationDetailed(allocationId, selectedDates, null, null);
    }

    /** Detailed variant with optional custom Booking Availability. */
    @Transactional
    public GenerationResult generateSlotsForAllocationDetailed(Long allocationId, List<LocalDate> selectedDates,
            LocalDateTime customOpensAt, LocalDateTime customClosesAt) {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        LocalDate today = now.toLocalDate();

        List<AllocationSchedule> schedules = scheduleRepository
                .findByAllocation_AllocationIdAndEnabledTrue(allocationId);

        GenerationResult result = new GenerationResult();
        if (schedules.isEmpty()) {
            return result;
        }

        Map<String, List<AllocationSchedule>> windowGroups = groupSchedulesByWindow(schedules, today);

        for (Map.Entry<String, List<AllocationSchedule>> entry : windowGroups.entrySet()) {
            generateSlotsForWindowGroup(entry.getValue(), now, today, selectedDates, result, customOpensAt, customClosesAt);
        }

        log.info("Generated {} unique time window slots for allocation {} ({} skipped)",
                result.getTotalGenerated(), allocationId, result.getTotalSkipped());

        if (result.getTotalGenerated() == 0 && result.getTotalSynced() == 0
                && result.getTotalSkipped() == 0 && result.getWarnings().isEmpty()) {
            result.addWarning(
                    "No booking slots were generated. Verify the allocation's schedules are enabled "
                            + "and either select one or more Slot Dates to generate for or configure a "
                            + "date-ranged schedule.");
        }
        return result;
    }

    /**
     * Group schedules by their time window signature.
     * Two schedules are in the same group if they have:
     * - Same duration
     * - Same daily start time
     * - Same daily end time
     * - Overlapping date ranges
     */
    private Map<String, List<AllocationSchedule>> groupSchedulesByWindow(
            List<AllocationSchedule> schedules, LocalDate today) {
        Map<String, List<AllocationSchedule>> groups = new LinkedHashMap<>();

        for (AllocationSchedule schedule : schedules) {
            if (!schedule.getEnabled()) continue;

            // Date-less schedules are recurring templates: they group like any
            // other schedule (so an explicit selected-dates run can cover every
            // selected date) but never participate in automatic generation.
            if (schedule.getStartDate() == null || schedule.getEndDate() == null) {
                String key = schedule.getSlotDurationMinutes() + "|"
                        + schedule.getDailyStartTime() + "|"
                        + schedule.getDailyEndTime();
                groups.computeIfAbsent(key, k -> new ArrayList<>()).add(schedule);
                continue;
            }

            if (schedule.getEndDate().isBefore(today)) continue;

            // Only generate from today or schedule's start date, whichever is later
            LocalDate effectiveStart = schedule.getStartDate().isBefore(today)
                    ? today : schedule.getStartDate();
            if (effectiveStart.isAfter(schedule.getEndDate())) continue;

            String key = schedule.getSlotDurationMinutes() + "|"
                    + schedule.getDailyStartTime() + "|"
                    + schedule.getDailyEndTime();

            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(schedule);
        }

        return groups;
    }

    /**
     * Generate unique time windows for a group of schedules with the same duration
     * and daily time window.
     */
    private int generateSlotsForWindowGroup(
            List<AllocationSchedule> schedules,
            LocalDateTime now,
            LocalDate today,
            List<LocalDate> selectedDates,
            GenerationResult result) {
        return generateSlotsForWindowGroup(schedules, now, today, selectedDates, result, null, null);
    }

    private int generateSlotsForWindowGroup(
            List<AllocationSchedule> schedules,
            LocalDateTime now,
            LocalDate today,
            List<LocalDate> selectedDates,
            GenerationResult result,
            LocalDateTime customOpensAt,
            LocalDateTime customClosesAt) {
        if (schedules.isEmpty()) return 0;
        if (selectedDates == null) {
            selectedDates = new ArrayList<>();
        }

        // Use the first schedule as reference for time window parameters
        AllocationSchedule refSchedule = schedules.get(0);
        int durationMinutes = refSchedule.getSlotDurationMinutes();
        int intervalMinutes = refSchedule.getSlotIntervalMinutes() != null
                && refSchedule.getSlotIntervalMinutes() > 0
                ? refSchedule.getSlotIntervalMinutes() : 0;
        int strideMinutes = durationMinutes + intervalMinutes;
        LocalTime dayStart = refSchedule.getDailyStartTime();
        LocalTime dayEnd = refSchedule.getDailyEndTime();

        // Date-ranged schedules drive the group's overall range. Date-less
        // template schedules do not constrain it — an explicit selected-dates run
        // must be able to cover ANY selected date.
        boolean hasUnbounded = schedules.stream()
                .anyMatch(s -> s.getStartDate() == null || s.getEndDate() == null);
        List<AllocationSchedule> datedSchedules = schedules.stream()
                .filter(s -> s.getStartDate() != null && s.getEndDate() != null)
                .collect(Collectors.toList());

        LocalDate minStartDate = datedSchedules.stream()
                .map(s -> s.getStartDate())
                .min((a, b) -> a.compareTo(b))
                .orElse(today);
        LocalDate maxEndDate = datedSchedules.stream()
                .map(s -> s.getEndDate())
                .max((a, b) -> a.compareTo(b))
                .orElse(today);

        boolean hasSelectedDates = selectedDates != null && !selectedDates.isEmpty();
        // Templates (date-less schedules) never drive automatic generation — they
        // materialize only when the admin explicitly selects dates to generate for.
        // Accepting the selection silently used to make a date-less schedule set
        // look like a success ("0 slot(s) generated" with no explanation), so we
        // surface a warning verbatim in the Bulk Generate result panel instead.
        if (!hasSelectedDates && datedSchedules.isEmpty()) {
            if (result.getWarnings().stream().noneMatch(w -> w.contains("No Slot Dates were selected"))) {
                result.addWarning(
                        "No Slot Dates were selected and no schedule has a fixed date range — "
                                + "nothing was generated. Add one or more Slot Dates in the Bulk Generate "
                                + "dialog (or give a schedule a start/end date) to generate slots from "
                                + "these date-less recurring templates.");
            }
            return 0;
        }

        // Only generate from today or the earliest start date
        LocalDate effectiveStart = minStartDate.isBefore(today) ? today : minStartDate;
        if (!datedSchedules.isEmpty() && effectiveStart.isAfter(maxEndDate)) return 0;

        // Collect all eligible allocations across all schedules in this group
        Set<Long> eligibleAllocationIds = new LinkedHashSet<>();
        Map<Long, VenueAllocation> allocationMap = new HashMap<>();
        Map<Long, Integer> allocationCapacities = new HashMap<>();

        for (AllocationSchedule schedule : schedules) {
            VenueAllocation allocation = schedule.getAllocation();
            if (allocation.getEnabled()) {
                eligibleAllocationIds.add(allocation.getAllocationId());
                allocationMap.put(allocation.getAllocationId(), allocation);
                allocationCapacities.put(allocation.getAllocationId(), allocation.getCapacity());
            }
        }

        if (eligibleAllocationIds.isEmpty()) return 0;

        // Generate unique time windows within the date range
        List<BookingSlot> generated = new ArrayList<>();
        int newlyCreated = 0;

        // If specific dates were selected, generate only for those dates
        // (filtered to be within the schedule's effective range)
        List<LocalDate> datesToProcess;
        if (hasSelectedDates) {
            if (hasUnbounded) {
                // A template schedule covers every explicitly selected date, so
                // there is no range to filter the selection against.
                datesToProcess = selectedDates.stream()
                        .sorted()
                        .collect(Collectors.toList());
            } else {
                datesToProcess = selectedDates.stream()
                        .filter(d -> !d.isBefore(effectiveStart) && !d.isAfter(maxEndDate))
                        .sorted()
                        .collect(Collectors.toList());
            }
        } else {
            datesToProcess = new ArrayList<>();
            LocalDate dayCursor = effectiveStart;
            while (!dayCursor.isAfter(maxEndDate)) {
                datesToProcess.add(dayCursor);
                dayCursor = dayCursor.plusDays(1);
            }
        }

        for (LocalDate dayCursor : datesToProcess) {
            // Allocations that are actually scheduled on this specific date. Only these
            // contribute capacity and eligibility mappings for windows on this date, so a
            // slot's maxCapacity is the true aggregate of the allocations covering it
            // (not a flat sum over allocations from unrelated dates in the same group).
            Set<Long> dateEligibleIds = new LinkedHashSet<>();
            List<AllocationSchedule> coveringSchedules = new ArrayList<>();
            for (AllocationSchedule schedule : schedules) {
                VenueAllocation allocation = schedule.getAllocation();
                boolean coversDate;
                if (schedule.getStartDate() == null || schedule.getEndDate() == null) {
                    // Template schedule: contributes only on dates the admin
                    // explicitly selected for generation, never in the auto path.
                    coversDate = hasSelectedDates;
                } else {
                    coversDate = !dayCursor.isBefore(schedule.getStartDate())
                            && !dayCursor.isAfter(schedule.getEndDate());
                }
                if (allocation.getEnabled() && coversDate) {
                    dateEligibleIds.add(allocation.getAllocationId());
                    coveringSchedules.add(schedule);
                }
            }

            // Booking Availability (Open At) is computed PER SLOT DATE from the schedules
            // actually covering that date — the earliest Open At wins (unless custom Open At is provided).
            // It is completely independent of Slot Date's venue time window (dayStart/dayEnd below) and of
            // the assessment duration; it only decides when students may start booking.
            // A schedule-less fallback of now is truncated to seconds so a generated slot
            // is bookable in its very first second (see BookingSlotAdminService.createSlot).
            final LocalDateTime dateOpensAt = customOpensAt != null
                    ? customOpensAt
                    : coveringSchedules.stream()
                            .map(s -> s.getBookingOpensAt())
                            .filter(Objects::nonNull)
                            .min((a, b) -> a.compareTo(b))
                            .orElse(now.withNano(0));
            final LocalDateTime dateClosesAt = customClosesAt;

            if (!dateEligibleIds.isEmpty()) {
                LocalTime slotStart = dayStart;

                while (true) {
                    LocalTime slotEnd = slotStart.plusMinutes(durationMinutes);

                    // Don't create slots that extend beyond the daily end time
                    if (slotEnd.isAfter(dayEnd)) break;

                    LocalDateTime startDateTime = dayCursor.atTime(slotStart);
                    LocalDateTime endDateTime = dayCursor.atTime(slotEnd);

                    // Skip slots whose end time has already passed
                    if (endDateTime.isBefore(now)) {
                        slotStart = slotStart.plusMinutes(strideMinutes);
                        continue;
                    }

                    // Open At must be strictly BEFORE the slot start (spec §4).
                    // A window whose Open At is at/after the assessment start would be a
                    // dead slot — students could never book it — so it is refused with a
                    // warning instead of silently created.
                    if (dateOpensAt != null && !dateOpensAt.isBefore(startDateTime)) {
                        result.recordSkipped("Skipped " + startDateTime
                                + " – " + endDateTime
                                + " — Booking Availability (Open At " + dateOpensAt
                                + ") is not before the slot start. Open At must be earlier than the assessment start.");
                        slotStart = slotStart.plusMinutes(strideMinutes);
                        continue;
                    }

                    // Booking Closes At, if set, must be strictly AFTER Open At.
                    if (dateClosesAt != null && dateOpensAt != null && !dateClosesAt.isAfter(dateOpensAt)) {
                        result.recordSkipped("Skipped " + startDateTime
                                + " – " + endDateTime
                                + " — Booking Availability (Booking Closes At " + dateClosesAt
                                + ") must be after Open At (" + dateOpensAt + ").");
                        slotStart = slotStart.plusMinutes(strideMinutes);
                        continue;
                    }

                    // Dedup against slots created in THIS generation run and against
                    // windows that already exist in the DB. The generator produces ONE
                    // BookingSlot per unique (start, end, duration) window (BookingSlotAdminService
                    // rejects the same window with 409 and a unique index enforces it), so a
                    // table-wide lookup is safe. Re-running generation (daily job, startup,
                    // admin regenerate) therefore never duplicates an existing window — it
                    // only creates missing windows and syncs new allocation/eligibility
                    // mappings onto the ones that already exist.
                    boolean alreadyHandled = generated.stream().anyMatch(existing ->
                            existing.getStartDateTime().equals(startDateTime)
                                    && existing.getEndDateTime().equals(endDateTime)
                                    && Objects.equals(existing.getDurationMinutes(), durationMinutes))
                            || slotRepository
                                    .findByStartDateTimeAndEndDateTimeAndDurationMinutes(
                                            startDateTime, endDateTime, durationMinutes)
                                    .isPresent();

                    if (!alreadyHandled) {
                        // Compute maxCapacity as sum of capacities of allocations covering THIS date
                        int maxCapacity = dateEligibleIds.stream()
                                .mapToInt(id -> allocationCapacities.getOrDefault(id, 0))
                                .sum();

                        // Create the slot with Booking Availability (opensAt & optional closesAt)
                        BookingSlot slot = BookingSlot.builder()
                                .startDateTime(startDateTime)
                                .endDateTime(endDateTime)
                                .durationMinutes(durationMinutes)
                                .maxCapacity(maxCapacity)
                                .bookedCount(0)
                                .opensAt(dateOpensAt)
                                .closesAt(dateClosesAt)
                                .status(BookingSlot.SlotStatus.ACTIVE)
                                .createdAt(now)
                                .build();
                        slot = slotRepository.save(slot);

                        // Map only to allocations covering this date
                        for (Long allocationId : dateEligibleIds) {
                            VenueAllocation allocation = allocationMap.get(allocationId);
                            int capacity = allocationCapacities.getOrDefault(allocationId, 0);

                            BookingSlotAllocation slotAllocation = BookingSlotAllocation.builder()
                                    .slot(slot)
                                    .allocation(allocation)
                                    .allocationCapacity(capacity)
                                    .priority(allocation.getPriority())
                                    .build();
                            slotAllocationRepository.save(slotAllocation);
                        }

                        // Map to all eligible courses/levels/assessments from allocations covering this date
                        Set<String> eligibilityKeys = new HashSet<>();
                        for (Long allocationId : dateEligibleIds) {
                            List<AllocationEligibility> allocEligibilities =
                                    allocationEligibilityRepository.findByAllocation_AllocationId(allocationId);

                            for (AllocationEligibility allocElig : allocEligibilities) {
                                // Create a unique key to avoid duplicate eligibilities
                                String key = (allocElig.getCourse() != null ? allocElig.getCourse().getCourseId() : "null")
                                        + "|"
                                        + (allocElig.getLevel() != null ? allocElig.getLevel().getLevelId() : "null")
                                        + "|"
                                        + (allocElig.getAssessment() != null ? allocElig.getAssessment().getAssessmentId() : "null");

                                if (eligibilityKeys.add(key)) {
                                    BookingSlotEligibility eligibility = BookingSlotEligibility.builder()
                                            .slot(slot)
                                            .course(allocElig.getCourse())
                                            .level(allocElig.getLevel())
                                            .assessment(allocElig.getAssessment())
                                            .build();
                                    slotEligibilityRepository.save(eligibility);
                                }
                            }
                        }

                        generated.add(slot);
                        newlyCreated++;
                        result.recordGenerated(dayCursor);
                    } else {
                        // Window already exists (DB): honor it, keep its bookings intact, and
                        // sync any allocations/eligibilities/capacity added since it was last run.
                        // Existing Open At/closesAt are deliberately NOT overwritten — a per-slot
                        // Open At set by an admin (or a prior run's schedule value) is preserved.
                        slotRepository
                                .findByStartDateTimeAndEndDateTimeAndDurationMinutes(
                                        startDateTime, endDateTime, durationMinutes)
                                .ifPresent(existingSlot -> {
                                    syncExistingSlot(existingSlot, dateEligibleIds, allocationMap, allocationCapacities);
                                    generated.add(existingSlot);
                                });
                        result.recordSynced();
                    }

                    slotStart = slotStart.plusMinutes(strideMinutes);
                }
            }
        }

        return newlyCreated;
    }

    /**
     * Idempotent re-run handling for a window that already exists in the DB:
     * raise maxCapacity if the covered allocations' aggregate grew (never shrink —
     * existing bookings must stay valid), add missing slot→allocation mappings, and
     * add missing slot→eligibility mappings for newly-created AllocationEligibility rows.
     */
    private void syncExistingSlot(BookingSlot slot, Set<Long> dateEligibleIds,
            Map<Long, VenueAllocation> allocationMap, Map<Long, Integer> allocationCapacities) {
        int desiredCapacity = dateEligibleIds.stream()
                .mapToInt(id -> allocationCapacities.getOrDefault(id, 0))
                .sum();
        int currentCap = slot.getMaxCapacity() != null ? slot.getMaxCapacity() : desiredCapacity;
        if (desiredCapacity > currentCap) {
            slot.setMaxCapacity(desiredCapacity);
            slotRepository.save(slot);
        }

        for (Long allocationId : dateEligibleIds) {
            VenueAllocation allocation = allocationMap.get(allocationId);
            if (allocation == null) continue;
            if (slotAllocationRepository.findBySlot_SlotIdAndAllocation_AllocationId(
                    slot.getSlotId(), allocationId) == null) {
                slotAllocationRepository.save(BookingSlotAllocation.builder()
                        .slot(slot)
                        .allocation(allocation)
                        .allocationCapacity(allocationCapacities.getOrDefault(allocationId, 0))
                        .priority(allocation.getPriority())
                        .build());
            }
        }

        Set<String> existingKeys = slotEligibilityRepository.findBySlot_SlotId(slot.getSlotId()).stream()
                .map(e -> (e.getCourse() != null ? e.getCourse().getCourseId() : "null")
                        + "|"
                        + (e.getLevel() != null ? e.getLevel().getLevelId() : "null")
                        + "|"
                        + (e.getAssessment() != null ? e.getAssessment().getAssessmentId() : "null"))
                .collect(Collectors.toSet());
        Set<String> wantedKeys = new HashSet<>();
        for (Long allocationId : dateEligibleIds) {
            VenueAllocation allocation = allocationMap.get(allocationId);
            if (allocation == null) continue;
            for (AllocationEligibility elig : allocationEligibilityRepository.findByAllocation_AllocationId(allocationId)) {
                String key = (elig.getCourse() != null ? elig.getCourse().getCourseId() : "null")
                        + "|"
                        + (elig.getLevel() != null ? elig.getLevel().getLevelId() : "null")
                        + "|"
                        + (elig.getAssessment() != null ? elig.getAssessment().getAssessmentId() : "null");
                if (!existingKeys.contains(key) && wantedKeys.add(key)) {
                    slotEligibilityRepository.save(BookingSlotEligibility.builder()
                            .slot(slot)
                            .course(elig.getCourse())
                            .level(elig.getLevel())
                            .assessment(elig.getAssessment())
                            .build());
                }
            }
        }
    }
}
