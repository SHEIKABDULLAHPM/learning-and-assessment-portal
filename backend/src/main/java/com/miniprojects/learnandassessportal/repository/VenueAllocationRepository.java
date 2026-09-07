package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.VenueAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface VenueAllocationRepository extends JpaRepository<VenueAllocation, Long> {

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
}
