package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentObeSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AssessmentObeSnapshotRepository extends JpaRepository<AssessmentObeSnapshot, Long> {

    Optional<AssessmentObeSnapshot> findByAttemptId(Long attemptId);

    Optional<AssessmentObeSnapshot> findByResultId(Long resultId);

    List<AssessmentObeSnapshot> findByResultIdIn(Collection<Long> resultIds);

    List<AssessmentObeSnapshot> findByAssessmentIdOrderBySnapshotIdAsc(Long assessmentId);
}
