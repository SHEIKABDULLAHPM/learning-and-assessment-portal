package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.QuizAttemptQuestion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuizAttemptQuestionRepository extends JpaRepository<QuizAttemptQuestion, Long> {

    /** The frozen per-attempt question set, in drawn order. */
    List<QuizAttemptQuestion> findByAttempt_AttemptIdOrderByPositionAsc(Long attemptId);

    boolean existsByAttempt_AttemptId(Long attemptId);

    /** FK-safe cleanup: attempt-question rows must be removed before their attempt/quiz. */
    void deleteByAttempt_AttemptId(Long attemptId);

    void deleteByAttempt_Student_UserId(Integer userId);

    void deleteByAttempt_Quiz_QuizId(Long quizId);

    void deleteByAttempt_Quiz_Module_ModuleId(Integer moduleId);

    void deleteByAttempt_Quiz_Module_Course_CourseId(Integer courseId);
}
