package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AllocationEligibility;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface AllocationEligibilityRepository extends JpaRepository<AllocationEligibility, Long> {

    List<AllocationEligibility> findByAllocation_AllocationId(Long allocationId);

    void deleteByAllocation_AllocationId(Long allocationId);

    /** NO ACTION FK guard: venue-allocation eligibilities scope a level and block its delete. */
    long countByLevel_LevelId(Long levelId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AllocationEligibility e WHERE e.assessment.assessmentId = :assessmentId")
    void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);

    /**
     * Delete all eligibilities scoped to the given course.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM AllocationEligibility e WHERE e.course.courseId = :courseId")
    void deleteByCourse_CourseId(@Param("courseId") Integer courseId);

    /**
     * Null-safe duplicate check. course/level/assessment are all nullable
     * ("all courses", "all levels in the course", "all assessments in the level"),
     * so the check must compare null == null in SQL. The legacy derived method
     * emitted {@code level_id = null} which never matches in MySQL.
     */
    @Query("SELECT COUNT(e) > 0 FROM AllocationEligibility e " +
           "WHERE e.allocation.allocationId = :allocationId " +
           "AND ((:courseId IS NULL AND e.course IS NULL) OR (:courseId IS NOT NULL AND e.course.courseId = :courseId)) " +
           "AND ((:levelId IS NULL AND e.level IS NULL) OR (:levelId IS NOT NULL AND e.level.levelId = :levelId)) " +
           "AND ((:assessmentId IS NULL AND e.assessment IS NULL) OR (:assessmentId IS NOT NULL AND e.assessment.assessmentId = :assessmentId))")
    boolean existsDuplicate(
            @Param("allocationId") Long allocationId,
            @Param("courseId") Integer courseId,
            @Param("levelId") Long levelId,
            @Param("assessmentId") Long assessmentId);
}
