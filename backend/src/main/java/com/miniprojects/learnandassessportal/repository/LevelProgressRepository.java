package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CourseLevel;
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

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM LevelProgress p WHERE p.course.courseId = :courseId")
    void deleteByCourse_CourseId(@Param("courseId") Integer courseId);

    void deleteByStudent_UserId(Integer userId);

    void deleteByLevel_LevelId(Long levelId);
}
