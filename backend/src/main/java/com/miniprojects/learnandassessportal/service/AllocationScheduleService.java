package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AllocationScheduleRequest;
import com.miniprojects.learnandassessportal.model.AllocationSchedule;
import com.miniprojects.learnandassessportal.model.VenueAllocation;
import com.miniprojects.learnandassessportal.repository.AllocationScheduleRepository;
import com.miniprojects.learnandassessportal.repository.VenueAllocationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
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

        AllocationSchedule schedule = AllocationSchedule.builder()
                .allocation(allocation)
                .slotDurationMinutes(request.getSlotDurationMinutes())
                .slotIntervalMinutes(request.getSlotIntervalMinutes() != null ? request.getSlotIntervalMinutes() : 0)
                .dailyStartTime(request.getDailyStartTime())
                .dailyEndTime(request.getDailyEndTime())
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .bookingOpensAt(request.getBookingOpensAt())
                .enabled(request.getEnabled() != null ? request.getEnabled() : true)
                .build();
        schedule = scheduleRepository.save(schedule);

        // Auto-generate booking slots from this schedule. The booking_slots
        // (what the student UI consumes) are generated so a schedule created here
        // shows up as a bookable window.
        int totalGenerated = 0;
        try {
            int generated = slotGenerator.generateSlotsForAllocation(allocationId);
            totalGenerated += generated;
            log.info("Generated {} booking slots for allocation {}", generated, allocationId);
        } catch (Exception ex) {
            log.error("Failed to generate booking slots for allocation {}: {}", allocationId, ex.getMessage());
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
        if (request.getStartDate() == null || request.getEndDate() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date and end date are required");
        }
        if (request.getStartDate().isAfter(request.getEndDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date must be on or before end date");
        }
        if (request.getBookingOpensAt() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Booking opens at time is required");
        }
    }
}
