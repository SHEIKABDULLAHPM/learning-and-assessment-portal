package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.Assessment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AssessmentRepository extends JpaRepository<Assessment, Long> {
    @EntityGraph(attributePaths = {"level", "level.course"})
    List<Assessment> findByInstructor_EmailOrderByScheduledAtDesc(String email);

    /** Assessments owned by a user id (deletion guard, ADM-01). */
    List<Assessment> findByInstructor_UserId(Integer userId);

    @EntityGraph(attributePaths = {"level", "level.course"})
    List<Assessment> findByCourse_CourseIdOrderByScheduledAtDesc(Integer courseId);

    @EntityGraph(attributePaths = {"level", "level.course"})
    List<Assessment> findByStatusOrderByScheduledAtAsc(Assessment.AssessmentStatus status);

    @EntityGraph(attributePaths = {"level", "level.course"})
    List<Assessment> findAllByOrderByScheduledAtDesc();

    @EntityGraph(attributePaths = {"level", "level.course"})
    java.util.Optional<Assessment> findFirstByCourse_CourseIdOrderByCreatedAtDesc(Integer courseId);

    void deleteByCourse_CourseId(Integer courseId);

    @EntityGraph(attributePaths = {"level", "level.course"})
    java.util.Optional<Assessment> findFirstByLevel_LevelIdOrderByCreatedAtDesc(Long levelId);

    /**
     * Deterministic latest-assessment lookup: {@code created_at} is NULL for legacy
     * rows (and NULLs sort arbitrarily), so the id tiebreak keeps multi-assessment
     * levels from picking a different paper on every call.
     */
    @EntityGraph(attributePaths = {"level", "level.course"})
    java.util.Optional<Assessment> findFirstByLevel_LevelIdOrderByCreatedAtDescAssessmentIdDesc(Long levelId);

    long countByStatus(Assessment.AssessmentStatus status);

    /**
     * Dashboard stat. Only level-linked assessments are counted — standalone assessments
     * are auto-generated when a course is created, not created by the instructor.
     */
    long countByInstructor_EmailAndLevelIsNotNull(String email);

    /**
     * The Live Monitoring roster's assessment scope, resolved entirely in the database.
     *
     * <p>{@code instructorEmail} is the ownership scope ({@code null} for an ADMIN, who
     * sees everything); {@code courseId} and {@code levelId} are the optional filters. The
     * previous implementation loaded every assessment — with its questions and level graph
     * — and then discarded the non-matching rows in memory, which transferred the whole
     * assessment catalogue on each roster refresh and depended on the Java-side id compare
     * being correct.</p>
     */
    @EntityGraph(attributePaths = {"course", "level"})
    @Query("SELECT a FROM Assessment a "
            + "WHERE (:instructorEmail IS NULL OR a.instructor.email = :instructorEmail) "
            + "AND (:courseId IS NULL OR a.course.courseId = :courseId) "
            + "AND (:levelId IS NULL OR a.level.levelId = :levelId) "
            + "ORDER BY a.scheduledAt DESC")
    List<Assessment> findMonitoringScope(@Param("instructorEmail") String instructorEmail,
                                         @Param("courseId") Integer courseId,
                                         @Param("levelId") Long levelId);

    /** NO ACTION FK guard: a level that still owns assessments cannot be deleted. */
    long countByLevel_LevelId(Long levelId);

    long countByCategory_CategoryId(Long categoryId);

    long countByType_TypeId(Long typeId);

    List<Assessment> findByCategory_CategoryId(Long categoryId);

    List<Assessment> findByType_TypeId(Long typeId);

    /**
     * Serializes concurrent bookings (and other write transactions) against the
     * SAME assessment row. bookSlot takes this lock before its capacity/
     * active-booking reads and the slot INSERT, so simultaneous bookers are
     * serialized and the capacity checks always see committed state.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Assessment a where a.assessmentId = :assessmentId")
    java.util.Optional<Assessment> findByIdForUpdate(@Param("assessmentId") Long assessmentId);

    @Modifying
    @Query("UPDATE Assessment a SET a.instructor = null WHERE a.instructor.userId = :userId")
    void updateInstructorNullByInstructorUserId(Integer userId);

    /**
     * Bulk remove a single assessment. Used as the FINAL step of the delete cascade:
     * every NO ACTION child is removed beforehand, so this one statement cannot trip
     * any FK. A bulk delete (instead of an entity remove) is required because entity
     * removal would cascade REMOVE onto rows this same transaction already bulk-deleted,
     * and Hibernate treats a 0-row cascade DELETE as an optimistic-lock failure.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Assessment a WHERE a.assessmentId = :assessmentId")
    void deleteByAssessmentIdBulk(@Param("assessmentId") Long assessmentId);
}
