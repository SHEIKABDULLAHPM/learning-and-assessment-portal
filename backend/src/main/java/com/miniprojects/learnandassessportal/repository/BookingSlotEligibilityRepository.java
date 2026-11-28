package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.BookingSlotEligibility;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BookingSlotEligibilityRepository extends JpaRepository<BookingSlotEligibility, Long> {

    /**
     * Find all eligibilities for a booking slot.
     */
    List<BookingSlotEligibility> findBySlot_SlotId(Long slotId);

    /** NO ACTION FK guard: booking-slot eligibilities scope a level and block its delete. */
    long countByLevel_LevelId(Long levelId);

    /**
     * Resolve every slot→eligibility row that authorises {@code assessmentId} on this slot.
     *
     * <p>Mirrors the scoping of
     * {@link BookingSlotRepository#findBookableSlotsForAssessment}: a
     * {@link BookingSlotEligibility} row is a hierarchical scope selector whose course,
     * level and assessment are each nullable ("all courses" / "all levels in the course"
     * / "all assessments in the level"), so a course-wide admin eligibility must authorise
     * every assessment of that course. Matching only on an exact {@code assessment_id}
     * would reject a slot the student was just offered.
     *
     * <p>A {@code null} {@code levelId} (level-less assessment) only matches eligibility
     * rows that are themselves level-wide, because {@code levelId = null} never matches
     * under SQL equality — so a level-scoped eligibility cannot leak to a level-less
     * assessment.
     *
     * @return the authorising rows; empty means the slot is not eligible for the assessment
     */
    @Query("SELECT e FROM BookingSlotEligibility e " +
           "WHERE e.slot.slotId = :slotId " +
           "AND (e.assessment IS NULL OR e.assessment.assessmentId = :assessmentId) " +
           "AND (e.course IS NULL OR e.course.courseId = :courseId) " +
           "AND (e.level IS NULL OR e.level.levelId = :levelId)")
    List<BookingSlotEligibility> findAuthorizingEligibilities(
            @Param("slotId") Long slotId,
            @Param("assessmentId") Long assessmentId,
            @Param("courseId") Integer courseId,
            @Param("levelId") Long levelId);

    /**
     * Find eligibility by slot and course.
     */
    BookingSlotEligibility findBySlot_SlotIdAndCourse_CourseId(Long slotId, Integer courseId);

    /**
     * Find eligibility by slot, course, and level.
     */
    BookingSlotEligibility findBySlot_SlotIdAndCourse_CourseIdAndLevel_LevelId(Long slotId, Integer courseId, Long levelId);

    /**
     * Find eligibility by slot, course, level, and assessment.
     */
    BookingSlotEligibility findBySlot_SlotIdAndCourse_CourseIdAndLevel_LevelIdAndAssessment_AssessmentId(
            Long slotId, Integer courseId, Long levelId, Long assessmentId);

    /**
     * Delete all eligibilities for a booking slot.
     */
    void deleteBySlot_SlotId(Long slotId);

    /**
     * Bulk-delete all eligibilities referencing a booking slot (JPQL, no entity hydration).
     * Used by the expired-slot cleanup sweep, which must stay bulk-only so the persistence
     * context never materializes entities that a prior bulk delete would orphan.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM BookingSlotEligibility e WHERE e.slot.slotId = :slotId")
    void deleteBySlotIdBulk(@Param("slotId") Long slotId);

    /**
     * Delete all eligibilities referencing the given assessment.
     */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM BookingSlotEligibility e WHERE e.assessment.assessmentId = :assessmentId")
    void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);

    /**
     * Delete all eligibilities scoped to the given course.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM BookingSlotEligibility e WHERE e.course.courseId = :courseId")
    void deleteByCourse_CourseId(@Param("courseId") Integer courseId);
}
