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

    /**
     * Find eligibility by slot and assessment.
     */
    BookingSlotEligibility findBySlot_SlotIdAndAssessment_AssessmentId(Long slotId, Long assessmentId);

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
     * Delete all eligibilities referencing the given assessment.
     */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM BookingSlotEligibility e WHERE e.assessment.id = :assessmentId")
    void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);

    /**
     * Delete all eligibilities scoped to the given course.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM BookingSlotEligibility e WHERE e.course.courseId = :courseId")
    void deleteByCourse_CourseId(@Param("courseId") Integer courseId);
}
