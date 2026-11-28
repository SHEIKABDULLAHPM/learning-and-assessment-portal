package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.LevelProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface LevelProgressRepository extends JpaRepository<LevelProgress, Long> {

    Optional<LevelProgress> findByLevel_LevelIdAndStudent_UserId(Long levelId, Integer userId);

    List<LevelProgress> findByStudent_UserIdAndCourse_CourseIdOrderByLevel_LevelNumberAsc(Integer userId, Integer courseId);

    List<LevelProgress> findByCourse_CourseId(Integer courseId);

    /** All students' progress for a specific level (admin enrollment view). */
    List<LevelProgress> findByLevel_LevelIdOrderByStudent_FullNameAsc(Long levelId);

    boolean existsByLevel_LevelIdAndStudent_UserId(Long levelId, Integer userId);

    /**
     * Aggregate level status counts in one query (ADM-14). Returns rows of
     * {@code [levelId, levelStatus, count]} so the level-wise report never materialises
     * every progress entity (and its student association) just to count four statuses.
     */
    @Query("SELECT p.level.levelId, p.levelStatus, COUNT(p) FROM LevelProgress p "
            + "WHERE p.level.levelId IN :levelIds GROUP BY p.level.levelId, p.levelStatus")
    List<Object[]> countStatusByLevelIds(@Param("levelIds") List<Long> levelIds);


    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM LevelProgress p WHERE p.course.courseId = :courseId")
    void deleteByCourse_CourseId(@Param("courseId") Integer courseId);

    void deleteByStudent_UserId(Integer userId);

    void deleteByLevel_LevelId(Long levelId);
}
