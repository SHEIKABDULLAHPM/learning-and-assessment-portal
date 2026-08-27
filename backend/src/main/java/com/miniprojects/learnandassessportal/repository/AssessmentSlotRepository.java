package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Collection;

public interface AssessmentSlotRepository extends JpaRepository<AssessmentSlot, Long> {
    List<AssessmentSlot> findByStudent_UserIdOrderByBookedAtDesc(Integer userId);
    List<AssessmentSlot> findByAssessment_AssessmentIdOrderByBookedAtDesc(Long assessmentId);
    Optional<AssessmentSlot> findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByBookedAtDesc(Long assessmentId, Integer userId);
    List<AssessmentSlot> findByAssessment_AssessmentIdAndStudent_UserIdOrderByBookedAtDesc(Long assessmentId, Integer userId);
    long countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(Long assessmentId, Integer userId, AssessmentSlot.SlotStatus status);
    boolean existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(Long assessmentId, Integer userId, Collection<AssessmentSlot.SlotStatus> statuses);
    Optional<AssessmentSlot> findFirstByAssessment_AssessmentIdAndSlotDateAndSlotIndex(
            Long assessmentId, LocalDate slotDate, Integer slotIndex);
    Optional<AssessmentSlot> findTopByAssessment_AssessmentIdAndStudent_UserIdAndSlotDateAndStatusIn(
            Long assessmentId, Integer userId, LocalDate slotDate, Collection<AssessmentSlot.SlotStatus> statuses);
    Optional<AssessmentSlot> findTopByAssessment_AssessmentIdAndStudent_UserIdAndSlotDateAndSlotIndex(
            Long assessmentId, Integer userId, LocalDate slotDate, Integer slotIndex);
    List<AssessmentSlot> findByAssessment_AssessmentIdAndStatusIn(
            Long assessmentId, Collection<AssessmentSlot.SlotStatus> statuses);
    List<AssessmentSlot> findByStatusInAndSlotDateBefore(
            Collection<AssessmentSlot.SlotStatus> statuses, LocalDate date);
    List<AssessmentSlot> findByStatusInAndSlotDateAndSlotTimeBefore(
            Collection<AssessmentSlot.SlotStatus> statuses, LocalDate date, LocalTime time);
    long countByAssessment_AssessmentIdAndStatusIn(
            Long assessmentId, Collection<AssessmentSlot.SlotStatus> statuses);
    long countByAssessment_AssessmentIdAndSlotDateAndSlotIndexAndStatusIn(
            Long assessmentId, LocalDate slotDate, Integer slotIndex,
            Collection<AssessmentSlot.SlotStatus> statuses);
    void deleteByAssessment_Course_CourseId(Integer courseId);
    void deleteByAssessment_AssessmentId(Long assessmentId);
    void deleteByStudent_UserId(Integer userId);

    /**
     * All active slots for a student on a given date, across ALL assessments.
     * Used by the cross-assessment time-overlap validator in bookSlot().
     */
    List<AssessmentSlot> findByStudent_UserIdAndSlotDateAndStatusIn(
            Integer userId, LocalDate slotDate, Collection<AssessmentSlot.SlotStatus> statuses);
}
