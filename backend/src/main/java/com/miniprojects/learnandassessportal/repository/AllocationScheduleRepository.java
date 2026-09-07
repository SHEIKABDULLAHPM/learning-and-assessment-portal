package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AllocationSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AllocationScheduleRepository extends JpaRepository<AllocationSchedule, Long> {

    List<AllocationSchedule> findByAllocation_AllocationIdAndEnabledTrue(Long allocationId);

    List<AllocationSchedule> findByAllocation_AllocationId(Long allocationId);

    List<AllocationSchedule> findByEnabledTrue();

    void deleteByAllocation_AllocationId(Long allocationId);
}
