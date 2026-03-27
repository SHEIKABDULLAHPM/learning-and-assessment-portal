<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Collection;

public interface AssessmentSlotRepository extends JpaRepository<AssessmentSlot, Long> {
    List<AssessmentSlot> findByStudent_UserIdOrderByBookedAtDesc(Integer userId);
    List<AssessmentSlot> findByAssessment_AssessmentIdOrderByBookedAtDesc(Long assessmentId);
    Optional<AssessmentSlot> findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByBookedAtDesc(Long assessmentId, Integer userId);
    boolean existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(Long assessmentId, Integer userId, Collection<AssessmentSlot.SlotStatus> statuses);
    boolean existsByAssessment_AssessmentIdAndSlotDateAndSlotIndex(Long assessmentId, LocalDate slotDate, Integer slotIndex);
    List<AssessmentSlot> findByBookedAtBefore(LocalDateTime cutoff);
    long countByAssessment_AssessmentIdAndSlotDateAndSlotIndex(Long assessmentId, LocalDate slotDate, Integer slotIndex);
    void deleteByAssessment_Course_CourseId(Integer courseId);
}
=======
package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Collection;

public interface AssessmentSlotRepository extends JpaRepository<AssessmentSlot, Long> {
    List<AssessmentSlot> findByStudent_UserIdOrderByBookedAtDesc(Integer userId);
    List<AssessmentSlot> findByAssessment_AssessmentIdOrderByBookedAtDesc(Long assessmentId);
    Optional<AssessmentSlot> findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByBookedAtDesc(Long assessmentId, Integer userId);
    boolean existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(Long assessmentId, Integer userId, Collection<AssessmentSlot.SlotStatus> statuses);
    boolean existsByAssessment_AssessmentIdAndSlotDateAndSlotIndex(Long assessmentId, LocalDate slotDate, Integer slotIndex);
    List<AssessmentSlot> findByBookedAtBefore(LocalDateTime cutoff);
    long countByAssessment_AssessmentIdAndSlotDateAndSlotIndex(Long assessmentId, LocalDate slotDate, Integer slotIndex);
    void deleteByAssessment_Course_CourseId(Integer courseId);
}
>>>>>>> Stashed changes
