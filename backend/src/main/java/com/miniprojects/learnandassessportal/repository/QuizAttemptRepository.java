package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.QuizAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, Long> {

    List<QuizAttempt> findByStudent_UserIdOrderByAttemptDateDesc(Integer userId);

    List<QuizAttempt> findByQuiz_QuizIdOrderByAttemptDateDesc(Long quizId);

    List<QuizAttempt> findByStudent_UserIdAndQuiz_QuizIdOrderByAttemptDateDesc(Integer userId, Long quizId);

    /** Completed (scored) attempts — used to resolve the authoritative latest percentage. */
    List<QuizAttempt> findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNotNullOrderByAttemptDateDesc(Integer userId, Long quizId);

    /** In-progress attempt (created on first open, not yet scored) — for re-entry continuity. */
    List<QuizAttempt> findByStudent_UserIdAndQuiz_QuizIdAndSubmittedAtIsNullOrderByAttemptDateDesc(Integer userId, Long quizId);

    List<QuizAttempt> findByStudent_UserIdAndQuiz_Module_ModuleIdOrderByAttemptDateDesc(Integer userId, Integer moduleId);

    List<QuizAttempt> findByStudent_UserIdAndQuiz_Module_ModuleIdAndSubmittedAtIsNotNullOrderByAttemptDateDesc(Integer userId, Integer moduleId);

    boolean existsByStudent_UserIdAndQuiz_Module_ModuleIdAndPercentageGreaterThanEqual(Integer userId, Integer moduleId, Double percentage);

    void deleteByQuiz_Module_ModuleId(Integer moduleId);
    void deleteByQuiz_QuizId(Long quizId);
    void deleteByQuiz_Module_Course_CourseId(Integer courseId);
    void deleteByStudent_UserId(Integer userId);
}
