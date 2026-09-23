package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.VenueAllocation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface VenueAllocationRepository extends JpaRepository<VenueAllocation, Long> {

    /**
     * Pessimistic write lock on a single allocation row. Booking lanes (slots) that share an
     * allocation all serialize on this row before running the per-allocation lane-count, so the
     * count+insert region is atomic per allocation and no cross-lane gap-lock deadlock is
     * possible (the per-slot lock alone only serializes one lane).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT va FROM VenueAllocation va WHERE va.allocationId = :id")
    Optional<VenueAllocation> findByIdForUpdate(@Param("id") Long id);

    List<VenueAllocation> findByEnabledTrueOrderByPriorityAsc();

    /** Find allocations that match a specific assessment (via direct or course-level mapping). */
    @Query("SELECT DISTINCT va FROM VenueAllocation va " +
           "JOIN va.eligibilities ae " +
           "WHERE va.enabled = true " +
           "AND (ae.assessment.assessmentId = :assessmentId " +
           "     OR (ae.assessment IS NULL AND ae.course.courseId = :courseId " +
           "         AND (ae.level IS NULL OR ae.level.levelId = :levelId))) " +
           "ORDER BY va.priority ASC")
    List<VenueAllocation> findAllocationsForAssessment(
            @Param("assessmentId") Long assessmentId,
            @Param("courseId") Integer courseId,
            @Param("levelId") Long levelId);

    List<VenueAllocation> findByVenue_VenueIdOrderByPriorityAsc(Long venueId);

    List<VenueAllocation> findByVenue_VenueId(Long venueId);

    /** Get all allocation IDs for a specific venue. */
    @Query("SELECT va.allocationId FROM VenueAllocation va WHERE va.venue.venueId = :venueId AND va.enabled = true")
    List<Long> findAllocationIdsByVenueId(@Param("venueId") Long venueId);
}
