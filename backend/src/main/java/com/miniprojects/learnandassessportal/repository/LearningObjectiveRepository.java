package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.LearningObjective;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface LearningObjectiveRepository extends JpaRepository<LearningObjective, Long> {

    List<LearningObjective> findByCourseIdOrderByObjectiveIdAsc(Integer courseId);

    List<LearningObjective> findByObjectiveIdIn(Collection<Long> objectiveIds);

    long countByTopicId(Long topicId);
}
