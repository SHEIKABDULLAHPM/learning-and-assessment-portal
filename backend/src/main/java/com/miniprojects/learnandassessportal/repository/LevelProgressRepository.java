package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.LevelProgress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LevelProgressRepository extends JpaRepository<LevelProgress, Long> {

    Optional<LevelProgress> findByLevel_LevelIdAndStudent_UserId(Long levelId, Integer userId);

    List<LevelProgress> findByStudent_UserIdAndCourse_CourseIdOrderByLevel_LevelNumberAsc(Integer userId, Integer courseId);

    List<LevelProgress> findByCourse_CourseId(Integer courseId);

    /** All students' progress for a specific level (admin enrollment view). */
    List<LevelProgress> findByLevel_LevelIdOrderByStudent_FullNameAsc(Long levelId);

    boolean existsByLevel_LevelIdAndStudent_UserId(Long levelId, Integer userId);

    void deleteByCourse_CourseId(Integer courseId);

    void deleteByStudent_UserId(Integer userId);

    void deleteByLevel_LevelId(Long levelId);
}
