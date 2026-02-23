package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.QuizAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {

    // Find all attempts by a specific student
    List<QuizAttempt> findByStudent_UserIdOrderByAttemptDateDesc(Integer userId);

    // Find all attempts for a specific quiz
    List<QuizAttempt> findByQuiz_QuizIdOrderByAttemptDateDesc(Long quizId);

    // Find attempts by student for a specific quiz
    List<QuizAttempt> findByStudent_UserIdAndQuiz_QuizIdOrderByAttemptDateDesc(Integer userId, Long quizId);

    // Find attempts by student for quizzes in a specific module
    List<QuizAttempt> findByStudent_UserIdAndQuiz_Module_ModuleIdOrderByAttemptDateDesc(Integer userId, Integer moduleId);

    // Delete all attempts for quizzes under a specific module
    void deleteByQuiz_Module_ModuleId(Integer moduleId);
}
