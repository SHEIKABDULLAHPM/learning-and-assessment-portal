package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AllocationSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public interface AllocationScheduleRepository extends JpaRepository<AllocationSchedule, Long> {

    List<AllocationSchedule> findByAllocation_AllocationIdAndEnabledTrue(Long allocationId);

    List<AllocationSchedule> findByAllocation_AllocationId(Long allocationId);

    List<AllocationSchedule> findByEnabledTrue();

    boolean existsByAllocation_AllocationIdAndSlotDurationMinutesAndSlotIntervalMinutesAndDailyStartTimeAndDailyEndTimeAndStartDateAndEndDate(
            Long allocationId, Integer slotDurationMinutes, Integer slotIntervalMinutes,
            LocalTime dailyStartTime, LocalTime dailyEndTime, LocalDate startDate, LocalDate endDate);

    void deleteByAllocation_AllocationId(Long allocationId);
}
