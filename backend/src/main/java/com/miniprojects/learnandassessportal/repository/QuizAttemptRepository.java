package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.QuizAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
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

    /**
     * Atomically finalises an attempt — but ONLY while it is still unsubmitted.
     *
     * <p>Returns 1 when this call performed the transition and 0 when the
     * attempt had already been submitted. A read-then-write
     * ({@code findById} → check {@code submittedAt != null} → {@code save}) is a
     * TOCTOU window: two concurrent submits both pass the check and both score
     * the attempt, so the "already submitted" conflict is never reported and the
     * second submit silently overwrites the first.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query("UPDATE QuizAttempt a SET a.submittedAt = :submittedAt, a.score = :score, "
         + "a.totalMarks = :totalMarks, a.percentage = :percentage "
         + "WHERE a.attemptId = :attemptId AND a.submittedAt IS NULL")
    int finaliseIfPending(@Param("attemptId") Long attemptId,
                           @Param("submittedAt") LocalDateTime submittedAt,
                           @Param("score") int score,
                           @Param("totalMarks") int totalMarks,
                           @Param("percentage") double percentage);

    /** NO ACTION FK guard: student quiz attempts are history and block a level delete. */
    long countByLevel_LevelId(Long levelId);

    void deleteByQuiz_Module_ModuleId(Integer moduleId);
    void deleteByQuiz_QuizId(Long quizId);
    void deleteByQuiz_Module_Course_CourseId(Integer courseId);
    void deleteByStudent_UserId(Integer userId);
}
