package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.LessonProgress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LessonProgressRepository extends JpaRepository<LessonProgress, Long> {

    /** All completed lessons for a student within a course. */
    List<LessonProgress> findByStudent_UserIdAndLesson_Module_Course_CourseId(Integer userId, Integer courseId);

    Optional<LessonProgress> findByStudent_UserIdAndLesson_LessonId(Integer userId, Long lessonId);

    boolean existsByStudent_UserIdAndLesson_LessonId(Integer userId, Long lessonId);

    // Cascade cleanup parity with the other repositories (course/lesson/user deletion).
    void deleteByLesson_LessonId(Long lessonId);
    void deleteByLesson_Module_ModuleId(Integer moduleId);
    void deleteByLesson_Module_Course_CourseId(Integer courseId);
    void deleteByStudent_UserId(Integer userId);

    /** All lesson-progress rows for a student within one level (used by the
     *  per-cycle reattempt reset to wipe lesson completion for a redo cycle). */
    void deleteByStudent_UserIdAndLesson_Module_Level_LevelId(Integer userId, Long levelId);
}
