package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.TimeExtension;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TimeExtensionRepository extends JpaRepository<TimeExtension, Long> {

    Optional<TimeExtension> findTopByAttempt_AttemptIdOrderByGrantedAtDesc(Long attemptId);

    List<TimeExtension> findByAttempt_AttemptIdOrderByGrantedAtDesc(Long attemptId);

    /** Find extensions granted at the slot level for a specific slot. */
    List<TimeExtension> findBySlot_SlotIdOrderByGrantedAtDesc(Long slotId);

    /** Delete all extensions linked to a specific slot. */
    void deleteBySlot_SlotId(Long slotId);

    /** Delete all extensions whose slot belongs to a given assessment. */
    void deleteBySlot_Assessment_AssessmentId(Long assessmentId);

    /** Delete all extensions linked to a specific attempt. */
    void deleteByAttempt_AttemptId(Long attemptId);

    /** Delete all extensions whose attempt belongs to a given assessment and student. */
    void deleteByAttempt_Assessment_AssessmentIdAndAttempt_Student_UserId(Long assessmentId, Integer userId);

    /** Delete all extensions linked to attempts of a given assessment (by attempt FK). */
    void deleteByAttempt_Assessment_AssessmentId(Long assessmentId);

    /** Delete all extensions whose attempt belongs to an assessment of a given course. */
    void deleteByAttempt_Assessment_Course_CourseId(Integer courseId);
}