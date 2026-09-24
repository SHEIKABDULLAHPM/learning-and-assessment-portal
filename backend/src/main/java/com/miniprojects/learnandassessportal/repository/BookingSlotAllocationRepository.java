package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.BookingSlotAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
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

    /**
     * Bulk-delete all allocations referencing a booking slot (JPQL, no entity hydration).
     * Used by the expired-slot cleanup sweep, which must stay bulk-only so the persistence
     * context never materializes entities that a prior bulk delete would orphan.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM BookingSlotAllocation a WHERE a.slot.slotId = :slotId")
    void deleteBySlotIdBulk(@Param("slotId") Long slotId);
}
