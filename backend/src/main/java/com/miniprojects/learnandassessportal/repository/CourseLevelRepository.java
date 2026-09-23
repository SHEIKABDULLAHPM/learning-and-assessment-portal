package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CourseLevel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CourseLevelRepository extends JpaRepository<CourseLevel, Long> {

    List<CourseLevel> findByCourse_CourseIdOrderByLevelNumberAsc(Integer courseId);

    Optional<CourseLevel> findByCourse_CourseIdAndLevelNumber(Integer courseId, Integer levelNumber);

    Optional<CourseLevel> findByLevelIdAndCourse_CourseId(Long levelId, Integer courseId);

    long countByCourse_CourseId(Integer courseId);

    long countByCourse_CourseIdAndStatus(Integer courseId, CourseLevel.LevelStatus status);

    boolean existsByCourse_CourseIdAndLevelNumber(Integer courseId, Integer levelNumber);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM CourseLevel cl WHERE cl.course.courseId = :courseId")
    void deleteByCourse_CourseId(@Param("courseId") Integer courseId);

    @Query("SELECT MAX(cl.levelNumber) FROM CourseLevel cl WHERE cl.course.courseId = :courseId")
    Optional<Integer> findMaxLevelNumberByCourseId(@Param("courseId") Integer courseId);
}
