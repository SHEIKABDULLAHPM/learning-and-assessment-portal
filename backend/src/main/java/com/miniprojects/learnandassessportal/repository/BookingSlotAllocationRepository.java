package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.BookingSlotAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BookingSlotAllocationRepository extends JpaRepository<BookingSlotAllocation, Long> {

    /**
     * Find all venue allocations eligible for a booking slot.
     */
    List<BookingSlotAllocation> findBySlot_SlotIdOrderByPriorityAsc(Long slotId);

    /**
     * Find allocation by slot and venue allocation.
     */
    BookingSlotAllocation findBySlot_SlotIdAndAllocation_AllocationId(Long slotId, Long allocationId);

    /**
     * Delete all allocations for a booking slot.
     */
    void deleteBySlot_SlotId(Long slotId);
}
