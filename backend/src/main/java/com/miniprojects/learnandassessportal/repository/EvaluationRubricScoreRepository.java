package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.EvaluationRubricScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EvaluationRubricScoreRepository extends JpaRepository<EvaluationRubricScore, Long> {
    List<EvaluationRubricScore> findByAttemptIdOrderByQuestionIdAsc(Long attemptId);
    Optional<EvaluationRubricScore> findByAttemptIdAndQuestionId(Long attemptId, Long questionId);
}

