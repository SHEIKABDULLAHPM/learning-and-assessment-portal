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
    private final VenueAllocationRepository allocationRepository;
    private final AllocationEligibilityRepository allocationEligibilityRepository;
    private final AllocationScheduleRepository scheduleRepository;

    /**
     * Generate BookingSlot entries for all active schedules across all allocations.
     * This is the centralized entry point for slot generation.
     *
     * @return the number of unique time windows generated
     */
    @Transactional
    public int generateAllSlots() {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        LocalDate today = now.toLocalDate();

        // Get all active schedules
        List<AllocationSchedule> schedules = scheduleRepository.findByEnabledTrue();

        // Group schedules by their time window signature (duration + daily start + daily end)
        // and date range, to find overlapping windows across allocations
        Map<String, List<AllocationSchedule>> windowGroups = groupSchedulesByWindow(schedules, today);

        int totalGenerated = 0;

        for (Map.Entry<String, List<AllocationSchedule>> entry : windowGroups.entrySet()) {
            List<AllocationSchedule> groupSchedules = entry.getValue();
            totalGenerated += generateSlotsForWindowGroup(groupSchedules, now, today);
        }

        log.info("Generated {} unique time window slots across all allocations", totalGenerated);
        return totalGenerated;
    }

    /**
     * Generate slots for a specific allocation's schedules.
     * Used when admin creates a new schedule.
     */
    @Transactional
    public int generateSlotsForAllocation(Long allocationId) {
        LocalDateTime now = AssessmentSlotTimeUtil.nowDateTime();
        LocalDate today = now.toLocalDate();

        List<AllocationSchedule> schedules = scheduleRepository
                .findByAllocation_AllocationIdAndEnabledTrue(allocationId);

        if (schedules.isEmpty()) {
            return 0;
        }

        Map<String, List<AllocationSchedule>> windowGroups = groupSchedulesByWindow(schedules, today);
        int totalGenerated = 0;

        for (Map.Entry<String, List<AllocationSchedule>> entry : windowGroups.entrySet()) {
            totalGenerated += generateSlotsForWindowGroup(entry.getValue(), now, today);
        }

        log.info("Generated {} unique time window slots for allocation {}", totalGenerated, allocationId);
        return totalGenerated;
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
            LocalDate today) {
        if (schedules.isEmpty()) return 0;

        // Use the first schedule as reference for time window parameters
        AllocationSchedule refSchedule = schedules.get(0);
        int durationMinutes = refSchedule.getSlotDurationMinutes();
        int intervalMinutes = refSchedule.getSlotIntervalMinutes() != null
                && refSchedule.getSlotIntervalMinutes() > 0
                ? refSchedule.getSlotIntervalMinutes() : 0;
        int strideMinutes = durationMinutes + intervalMinutes;
        LocalTime dayStart = refSchedule.getDailyStartTime();
        LocalTime dayEnd = refSchedule.getDailyEndTime();

        // Determine the overall date range across all schedules in this group
        LocalDate minStartDate = schedules.stream()
                .map(AllocationSchedule::getStartDate)
                .min(LocalDate::compareTo)
                .orElse(today);
        LocalDate maxEndDate = schedules.stream()
                .map(AllocationSchedule::getEndDate)
                .max(LocalDate::compareTo)
                .orElse(today);

        // Only generate from today or the earliest start date
        LocalDate effectiveStart = minStartDate.isBefore(today) ? today : minStartDate;
        if (effectiveStart.isAfter(maxEndDate)) return 0;

        // Use the earliest bookingOpensAt from all schedules
        LocalDateTime bookingOpensAt = schedules.stream()
                .map(AllocationSchedule::getBookingOpensAt)
                .min(LocalDateTime::compareTo)
                .orElse(now);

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
        LocalDate dayCursor = effectiveStart;

        while (!dayCursor.isAfter(maxEndDate)) {
            // Allocations that are actually scheduled on this specific date. Only these
            // contribute capacity and eligibility mappings for windows on this date, so a
            // slot's maxCapacity is the true aggregate of the allocations covering it
            // (not a flat sum over allocations from unrelated dates in the same group).
            Set<Long> dateEligibleIds = new LinkedHashSet<>();
            for (AllocationSchedule schedule : schedules) {
                VenueAllocation allocation = schedule.getAllocation();
                boolean coversDate = !dayCursor.isBefore(schedule.getStartDate())
                        && !dayCursor.isAfter(schedule.getEndDate());
                if (allocation.getEnabled() && coversDate) {
                    dateEligibleIds.add(allocation.getAllocationId());
                }
            }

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

                    // Dedup against slots created elsewhere in THIS generation run.
                    // We deliberately do NOT query the whole booking_slots table by
                    // (start, end, duration): multiple allocations legitimately share
                    // the same time window (each backed by its own capacity/eligibility
                    // mappings), so a table-wide unique lookup would throw when more
                    // than one such slot exists. Deduping in-memory keeps this pass
                    // idempotent within itself while honoring pre-existing slots.
                    boolean windowAlreadyGenerated = generated.stream().anyMatch(existing ->
                            existing.getStartDateTime().equals(startDateTime)
                                    && existing.getEndDateTime().equals(endDateTime)
                                    && Objects.equals(existing.getDurationMinutes(), durationMinutes));

                    if (!windowAlreadyGenerated) {
                        // Compute maxCapacity as sum of capacities of allocations covering THIS date
                        int maxCapacity = dateEligibleIds.stream()
                                .mapToInt(id -> allocationCapacities.getOrDefault(id, 0))
                                .sum();

                        // Create the slot
                        BookingSlot slot = BookingSlot.builder()
                                .startDateTime(startDateTime)
                                .endDateTime(endDateTime)
                                .durationMinutes(durationMinutes)
                                .maxCapacity(maxCapacity)
                                .bookedCount(0)
                                .opensAt(bookingOpensAt)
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
                            VenueAllocation allocation = allocationMap.get(allocationId);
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
                    }

                    slotStart = slotStart.plusMinutes(strideMinutes);
                }
            }
            dayCursor = dayCursor.plusDays(1);
        }

        return generated.size();
    }
}
