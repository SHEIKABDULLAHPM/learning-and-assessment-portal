package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CourseLearningOutcome;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CourseLearningOutcomeRepository extends JpaRepository<CourseLearningOutcome, Long> {

    List<CourseLearningOutcome> findByCourseIdOrderByCloIdAsc(Integer courseId);

    Optional<CourseLearningOutcome> findByCloIdAndCourseId(Long cloId, Integer courseId);

    boolean existsByCourseIdAndCodeIgnoreCase(Integer courseId, String code);

    boolean existsByCourseIdAndCodeIgnoreCaseAndCloIdNot(Integer courseId, String code, Long cloId);
}
