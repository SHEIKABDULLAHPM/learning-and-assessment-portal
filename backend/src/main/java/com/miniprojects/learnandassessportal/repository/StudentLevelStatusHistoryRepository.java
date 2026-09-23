package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.StudentLevelStatusHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface StudentLevelStatusHistoryRepository extends JpaRepository<StudentLevelStatusHistory, Long> {

    List<StudentLevelStatusHistory> findByStudent_UserIdOrderByCreatedAtDesc(Integer studentId);

    List<StudentLevelStatusHistory> findByStudent_UserIdAndCourse_CourseIdOrderByCreatedAtDesc(Integer studentId, Integer courseId);

    Page<StudentLevelStatusHistory> findByStudent_UserId(Integer studentId, Pageable pageable);

    void deleteByStudent_UserId(Integer userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM StudentLevelStatusHistory h WHERE h.course.courseId = :courseId")
    void deleteByCourse_CourseId(@Param("courseId") Integer courseId);

    void deleteByLevel_LevelId(Long levelId);
}