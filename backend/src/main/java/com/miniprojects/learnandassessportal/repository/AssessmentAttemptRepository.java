package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AssessmentAttemptRepository extends JpaRepository<AssessmentAttempt, Long> {

    Optional<AssessmentAttempt> findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
            Long assessmentId, Integer userId);

    List<AssessmentAttempt> findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(
            Long assessmentId, Integer userId);

    List<AssessmentAttempt> findByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByAttemptNumberDesc(
            Long assessmentId, Integer userId, Collection<AssessmentAttempt.AttemptStatus> statuses);

    Optional<AssessmentAttempt> findTopByAssessment_AssessmentIdAndStudent_UserIdAndStatusInOrderByAttemptNumberDesc(
            Long assessmentId, Integer userId, Collection<AssessmentAttempt.AttemptStatus> statuses);

    Optional<AssessmentAttempt> findByAssessment_AssessmentIdAndStudent_UserIdAndAttemptNumber(
            Long assessmentId, Integer userId, Integer attemptNumber);

    Optional<AssessmentAttempt> findBySlot_SlotId(Long slotId);

    Optional<AssessmentAttempt> findTopBySlot_SlotIdOrderByAttemptNumberDesc(Long slotId);

    List<AssessmentAttempt> findBySlot_SlotIdIn(Collection<Long> slotIds);

    boolean existsByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
            Long assessmentId, Integer userId, Collection<AssessmentAttempt.AttemptStatus> statuses);

    long countByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);

    long countByAssessment_AssessmentIdAndStudent_UserIdAndStatus(
            Long assessmentId, Integer userId, AssessmentAttempt.AttemptStatus status);

    long countByAssessment_AssessmentIdAndStudent_UserIdAndStatusIn(
            Long assessmentId, Integer userId, Collection<AssessmentAttempt.AttemptStatus> statuses);

    /** All active (non-terminal) attempts for a specific slot — used by slot-level time extension. */
    List<AssessmentAttempt> findBySlot_SlotIdAndStatusIn(Long slotId, Collection<AssessmentAttempt.AttemptStatus> statuses);

    /** All attempts for a specific slot (any status) — used for listing and audit. */
    List<AssessmentAttempt> findBySlot_SlotIdOrderByAttemptNumberDesc(Long slotId);
}