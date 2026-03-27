<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.QuizAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {

    List<QuizAttempt> findByStudent_UserIdOrderByAttemptDateDesc(Integer userId);

    List<QuizAttempt> findByQuiz_QuizIdOrderByAttemptDateDesc(Long quizId);

    List<QuizAttempt> findByStudent_UserIdAndQuiz_QuizIdOrderByAttemptDateDesc(Integer userId, Long quizId);

    List<QuizAttempt> findByStudent_UserIdAndQuiz_Module_ModuleIdOrderByAttemptDateDesc(Integer userId, Integer moduleId);

    boolean existsByStudent_UserIdAndQuiz_Module_ModuleIdAndPercentageGreaterThanEqual(Integer userId, Integer moduleId, Double percentage);

    void deleteByQuiz_Module_ModuleId(Integer moduleId);
    void deleteByQuiz_QuizId(Long quizId);
    void deleteByQuiz_Module_Course_CourseId(Integer courseId);
}
=======
package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.QuizAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {

    List<QuizAttempt> findByStudent_UserIdOrderByAttemptDateDesc(Integer userId);

    List<QuizAttempt> findByQuiz_QuizIdOrderByAttemptDateDesc(Long quizId);

    List<QuizAttempt> findByStudent_UserIdAndQuiz_QuizIdOrderByAttemptDateDesc(Integer userId, Long quizId);

    List<QuizAttempt> findByStudent_UserIdAndQuiz_Module_ModuleIdOrderByAttemptDateDesc(Integer userId, Integer moduleId);

    boolean existsByStudent_UserIdAndQuiz_Module_ModuleIdAndPercentageGreaterThanEqual(Integer userId, Integer moduleId, Double percentage);

    void deleteByQuiz_Module_ModuleId(Integer moduleId);
    void deleteByQuiz_QuizId(Long quizId);
    void deleteByQuiz_Module_Course_CourseId(Integer courseId);
}
>>>>>>> Stashed changes
