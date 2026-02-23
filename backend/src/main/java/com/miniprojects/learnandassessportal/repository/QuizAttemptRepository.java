package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.QuizAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {

    List<QuizAttempt> findByStudent_UserIdOrderByAttemptDateDesc(Integer userId);

    List<QuizAttempt> findByQuiz_QuizIdOrderByAttemptDateDesc(Long quizId);

    List<QuizAttempt> findByStudent_UserIdAndQuiz_QuizIdOrderByAttemptDateDesc(Integer userId, Long quizId);

    List<QuizAttempt> findByStudent_UserIdAndQuiz_Module_ModuleIdOrderByAttemptDateDesc(Integer userId, Integer moduleId);

    void deleteByQuiz_Module_ModuleId(Integer moduleId);
}
