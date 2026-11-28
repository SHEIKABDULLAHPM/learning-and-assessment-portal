package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AssessmentResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AssessmentResultRepository extends JpaRepository<AssessmentResult, Long> {
    Optional<AssessmentResult> findTopByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(Long assessmentId, Integer userId);

    /**
     * The result of ONE attempt.
     *
     * <p>Used to scope a student's result read to the attempt they are actually
     * looking at. Reading "the latest result row" instead handed a student the
     * score of an EARLIER attempt when their current attempt produced no result
     * (for example after a proctoring termination) — the page looked like it
     * described the exam they had just sat.
     */
    Optional<AssessmentResult> findFirstByAttempt_AttemptId(Long attemptId);
    List<AssessmentResult> findByStudent_UserIdOrderByCompletedAtDesc(Integer userId);
    List<AssessmentResult> findByAssessment_AssessmentIdOrderByPercentageDesc(Long assessmentId);
    List<AssessmentResult> findByAssessment_AssessmentIdAndCodeReviewEligibleTrueOrderByPercentageDesc(Long assessmentId);
    List<AssessmentResult> findByAssessment_Instructor_EmailOrderByCompletedAtDesc(String instructorEmail);
    long countByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);

    /** How many results of an assessment are still awaiting an instructor verdict. */
    long countByFinalStatus(AssessmentResult.FinalStatus finalStatus);

    /**
     * Dashboard stat: results across every level-linked assessment the instructor owns,
     * counted in the database rather than by loading a result list per assessment.
     */
    long countByAssessment_Instructor_EmailAndAssessment_LevelIsNotNull(String instructorEmail);

    long countByAssessment_AssessmentIdAndFinalStatus(Long assessmentId, AssessmentResult.FinalStatus finalStatus);
    List<AssessmentResult> findByAssessment_AssessmentIdAndStudent_UserIdOrderByAttemptNumberDesc(Long assessmentId, Integer userId);
    void deleteByAssessment_AssessmentIdAndStudent_UserId(Long assessmentId, Integer userId);
    /**
     * True when the student has a result still awaiting a MANUAL-correction verdict on
     * any assessment of this level. An exhausted per-cycle cap must NOT reset the level
     * while such a result exists — the verdict path (evaluateLevelAssessment) owns the
     * reset decision and would otherwise race a second, premature learning restart.
     */
    boolean existsByAssessment_Level_LevelIdAndStudent_UserIdAndFinalStatus(
            Long levelId, Integer studentId, AssessmentResult.FinalStatus finalStatus);
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM AssessmentResult r WHERE r.assessment.assessmentId = :assessmentId")
    void deleteByAssessment_AssessmentId(@Param("assessmentId") Long assessmentId);

    /**
     * Clears the result -> attempt pointer for every result of an assessment.
     *
     * <p>The mirror of
     * {@link AssessmentAttemptRepository#clearResultBackPointerByAssessmentId(Long)}:
     * the two FKs point at each other, so both must be cleared before either
     * side can be deleted.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AssessmentResult r SET r.attempt = null WHERE r.assessment.assessmentId = :assessmentId")
    int clearAttemptPointerByAssessmentId(@Param("assessmentId") Long assessmentId);

    /** Clears the result -> attempt pointer for one student's results. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AssessmentResult r SET r.attempt = null WHERE r.assessment.assessmentId = :assessmentId AND r.student.userId = :studentId")
    int clearAttemptPointerByAssessmentIdAndStudentId(
            @Param("assessmentId") Long assessmentId, @Param("studentId") Integer studentId);
    void deleteByAssessment_Course_CourseId(Integer courseId);

    /** Course-scoped mirror of {@link #clearAttemptPointerByAssessmentId(Long)}. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AssessmentResult r SET r.attempt = null WHERE r.assessment.course.courseId = :courseId")
    int clearAttemptPointerByCourseId(@Param("courseId") Integer courseId);
    void deleteByStudent_UserId(Integer userId);
    /** Student-scoped mirror of {@link #clearAttemptPointerByAssessmentId(Long)}. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AssessmentResult r SET r.attempt = null WHERE r.student.userId = :studentId")
    int clearAttemptPointerByStudentId(@Param("studentId") Integer studentId);

    /** One grouped query instead of a per-student count (N+1) when building slot lists. */
    @Query("select r.student.userId as userId, count(r) as cnt "
            + "from AssessmentResult r where r.assessment.assessmentId = :assessmentId "
            + "group by r.student.userId")
    List<Object[]> countByStudentForAssessment(@Param("assessmentId") Long assessmentId);

    /** True when the attempt already produced a result — it is no longer pristine. */
    boolean existsByAttempt_AttemptId(Long attemptId);
}
