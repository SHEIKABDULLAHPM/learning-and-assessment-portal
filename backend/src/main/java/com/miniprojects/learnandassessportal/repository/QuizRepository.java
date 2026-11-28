package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.Quiz;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuizRepository extends JpaRepository<Quiz, Long> {
    List<Quiz> findByModule_ModuleId(Integer moduleId);
    List<Quiz> findByLevel_LevelId(Long levelId);

    /** NO ACTION FK guard: a level that still owns level quizzes cannot be deleted. */
    long countByLevel_LevelId(Long levelId);

    void deleteByModule_ModuleId(Integer moduleId);
    void deleteByModule_Course_CourseId(Integer courseId);
}
