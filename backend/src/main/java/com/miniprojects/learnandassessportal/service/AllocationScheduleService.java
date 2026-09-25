package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AllocationScheduleRequest;
import com.miniprojects.learnandassessportal.model.AllocationSchedule;
import com.miniprojects.learnandassessportal.model.VenueAllocation;
import com.miniprojects.learnandassessportal.repository.AllocationScheduleRepository;
import com.miniprojects.learnandassessportal.repository.VenueAllocationRepository;
import com.miniprojects.learnandassessportal.util.AssessmentSlotTimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AllocationScheduleService {

    private final AllocationScheduleRepository scheduleRepository;
    private final VenueAllocationRepository allocationRepository;
    private final BookingSlotGenerator slotGenerator;

    @Transactional(readOnly = true)
    public List<AllocationSchedule> listByAllocation(Long allocationId) {
        return scheduleRepository.findByAllocation_AllocationId(allocationId);
    }

    @Transactional(readOnly = true)
    public AllocationSchedule getById(Long scheduleId) {
        return scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Allocation schedule not found"));
    }

    @Transactional
    public AllocationSchedule create(Long allocationId, AllocationScheduleRequest request) {
        VenueAllocation allocation = allocationRepository.findById(allocationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venue allocation not found"));
        validateRequest(request);

        // Duplicate-prevention at the backend layer: the same allocation cannot carry
        // two schedules with identical duration/interval/window/date settings (they
        // would generate the exact same booking windows). Null dates on a template
        // schedule simply never match the ranged duplicate query.
        boolean hasDateRange = request.getStartDate() != null && request.getEndDate() != null;
        if (scheduleRepository.existsByAllocation_AllocationIdAndSlotDurationMinutesAndSlotIntervalMinutesAndDailyStartTimeAndDailyEndTimeAndStartDateAndEndDate(
                allocationId,
                request.getSlotDurationMinutes(),
                request.getSlotIntervalMinutes() != null ? request.getSlotIntervalMinutes() : 0,
                request.getDailyStartTime(),
                request.getDailyEndTime(),
                hasDateRange ? request.getStartDate() : null,
                hasDateRange ? request.getEndDate() : null)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A schedule with these settings already exists for this allocation");
        }

        // Blank "Opens At" = bookable immediately (default to now). Kept optional so
        // the admin form can leave it empty without erroring.
        LocalDateTime bookingOpensAt = request.getBookingOpensAt() != null
                ? request.getBookingOpensAt()
                : AssessmentSlotTimeUtil.nowDateTime();
        // Booking Availability must be before the schedule's slots can start — a value
        // at/after the end of the range would make EVERY generated window dead.
        validateScheduleOpenAt(bookingOpensAt, request.getStartDate(), request.getEndDate(),
                request.getDailyEndTime());

        AllocationSchedule schedule = AllocationSchedule.builder()
                .allocation(allocation)
                .slotDurationMinutes(request.getSlotDurationMinutes())
                .slotIntervalMinutes(request.getSlotIntervalMinutes() != null ? request.getSlotIntervalMinutes() : 0)
                .dailyStartTime(request.getDailyStartTime())
                .dailyEndTime(request.getDailyEndTime())
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .bookingOpensAt(bookingOpensAt)
                .enabled(request.getEnabled() != null ? request.getEnabled() : true)
                .build();
        schedule = scheduleRepository.save(schedule);

        // Auto-generate booking slots from this schedule. Only schedules with an
        // explicit date range drive automatic generation — a date-less "template"
        // schedule has no dates to generate for and materializes only when the
        // admin explicitly selects dates (Bulk Slot Generation).
        int totalGenerated = 0;
        if (hasDateRange) {
            try {
                int generated = slotGenerator.generateSlotsForAllocation(allocationId);
                totalGenerated += generated;
                log.info("Generated {} booking slots for allocation {}", generated, allocationId);
            } catch (Exception ex) {
                log.error("Failed to generate booking slots for allocation {}: {}", allocationId, ex.getMessage());
            }
        } else {
            log.info("Schedule {} created as date-less template (no automatic generation)", schedule.getScheduleId());
        }
        schedule.setSlotCount(totalGenerated);

        return schedule;
    }

    @Transactional
    public AllocationSchedule update(Long scheduleId, AllocationScheduleRequest request) {
        AllocationSchedule schedule = getById(scheduleId);

        if (request.getSlotDurationMinutes() != null) {
            schedule.setSlotDurationMinutes(request.getSlotDurationMinutes());
        }
        if (request.getSlotIntervalMinutes() != null && request.getSlotIntervalMinutes() >= 0) {
            schedule.setSlotIntervalMinutes(request.getSlotIntervalMinutes());
        }
        if (request.getDailyStartTime() != null) {
            schedule.setDailyStartTime(request.getDailyStartTime());
        }
        if (request.getDailyEndTime() != null) {
            schedule.setDailyEndTime(request.getDailyEndTime());
        }
        if (request.getStartDate() != null) {
            schedule.setStartDate(request.getStartDate());
        }
        if (request.getEndDate() != null) {
            schedule.setEndDate(request.getEndDate());
        }
        if (request.getBookingOpensAt() != null) {
            schedule.setBookingOpensAt(request.getBookingOpensAt());
        }
        if (request.getEnabled() != null) {
            schedule.setEnabled(request.getEnabled());
        }

        // Validate the updated schedule
        if (schedule.getDailyStartTime() != null && schedule.getDailyEndTime() != null
                && !schedule.getDailyStartTime().isBefore(schedule.getDailyEndTime())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Daily start time must be before end time");
        }
        if (schedule.getStartDate() != null && schedule.getEndDate() != null
                && schedule.getStartDate().isAfter(schedule.getEndDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date must be on or before end date");
        }
        boolean hasStart = schedule.getStartDate() != null;
        boolean hasEnd = schedule.getEndDate() != null;
        if (hasStart != hasEnd) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Provide both start date and end date, or neither (a date-less schedule is a recurring template)");
        }
        // Booking Availability (Open At) must stay before the range's slots can start.
        validateScheduleOpenAt(schedule.getBookingOpensAt(), schedule.getStartDate(),
                schedule.getEndDate(), schedule.getDailyEndTime());

        return scheduleRepository.save(schedule);
    }

    @Transactional
    public void delete(Long scheduleId) {
        AllocationSchedule schedule = getById(scheduleId);
        scheduleRepository.delete(schedule);
    }

    @Transactional
    public int regenerateSlots(Long scheduleId) {
        AllocationSchedule schedule = getById(scheduleId);

        // Re-run generation for this schedule's allocation so the student-facing
        // booking_slots (and their slot→allocation/eligibility mappings) stay in sync.
        int regenerated = 0;
        try {
            regenerated = slotGenerator.generateSlotsForAllocation(schedule.getAllocation().getAllocationId());
        } catch (Exception ex) {
            log.error("Failed to regenerate booking slots for allocation {}: {}",
                    schedule.getAllocation().getAllocationId(), ex.getMessage());
        }

        return regenerated;
    }

    private void validateRequest(AllocationScheduleRequest request) {
        if (request.getSlotDurationMinutes() == null || request.getSlotDurationMinutes() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Slot duration must be at least 1 minute");
        }
        if (request.getSlotIntervalMinutes() != null && request.getSlotIntervalMinutes() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Slot interval cannot be negative");
        }
        if (request.getDailyStartTime() == null || request.getDailyEndTime() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Daily start and end times are required");
        }
        if (!request.getDailyStartTime().isBefore(request.getDailyEndTime())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Daily start time must be before end time");
        }
        // Dates are optional (a schedule with neither is a recurring template that
        // only materializes for explicitly selected dates), but a partial range is
        // always a mistake.
        boolean hasStart = request.getStartDate() != null;
        boolean hasEnd = request.getEndDate() != null;
        if (hasStart != hasEnd) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Provide both start date and end date, or neither (a date-less schedule is a recurring template)");
        }
        if (hasStart && request.getStartDate().isAfter(request.getEndDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date must be on or before end date");
        }
    }

    /**
     * Booking Availability (Open At) validation at the SCHEDULE level (spec §4).
     *
     * <p>For a dated schedule the Open At must be strictly before the end of the
     * schedule's daily window on its last date — i.e. before the latest slot it
     * could ever generate starts to be bookable. A later value would generate
     * only dead windows (Open At never before slot start). The generator still
     * enforces the strict per-slot check; this gives the admin an immediate 400
     * instead of a silent run that skips everything.
     *
     * <p>Date-less template schedules cannot be checked here (no dates yet) —
     * they are validated per slot during Bulk Slot Generation.
     */
    private void validateScheduleOpenAt(LocalDateTime opensAt, LocalDate startDate, LocalDate endDate,
            LocalTime dailyEndTime) {
        if (opensAt == null || startDate == null || endDate == null || dailyEndTime == null) {
            return;
        }
        LocalDateTime lastSlotStartBound = endDate.atTime(dailyEndTime);
        // A range that has already fully passed generates nothing — the Open At can
        // no longer create a dead window, so don't block unrelated edits to it.
        if (!lastSlotStartBound.isAfter(AssessmentSlotTimeUtil.nowDateTime())) {
            return;
        }
        if (!opensAt.isBefore(lastSlotStartBound)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Booking Availability (Open At " + opensAt + ") must be before the schedule's last "
                    + "slot window (" + lastSlotStartBound + "). A later Open At would leave every "
                    + "generated slot unbookable.");
        }
    }
}
