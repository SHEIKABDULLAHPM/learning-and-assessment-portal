package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentSectionProgress;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AssessmentSectionProgressRepository extends JpaRepository<AssessmentSectionProgress, Long> {

    Optional<AssessmentSectionProgress> findByAttempt_AttemptIdAndSection_SectionId(Long attemptId, Long sectionId);

    List<AssessmentSectionProgress> findByAttempt_AttemptId(Long attemptId);

    /**
     * Locking read used when accruing time.
     *
     * <p>The accrual is a read-modify-write ({@code timeSpent += now - lastEnteredAt}), so
     * two concurrent heartbeats on the same section would otherwise both read the same
     * {@code timeSpentSeconds} and the second commit would silently discard the first
     * one's interval — letting a student extend their own time budget by racing requests.
     * The pessimistic write lock serialises accrual per (attempt, section).</p>
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM AssessmentSectionProgress p WHERE p.attempt.attemptId = :attemptId "
            + "AND p.section.sectionId = :sectionId")
    Optional<AssessmentSectionProgress> findForUpdate(@Param("attemptId") Long attemptId,
                                                      @Param("sectionId") Long sectionId);
}
