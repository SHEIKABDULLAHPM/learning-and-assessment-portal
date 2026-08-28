package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.Lesson;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LessonRepository extends JpaRepository<Lesson, Long> {
    List<Lesson> findByModule_ModuleIdOrderByLessonOrderAsc(Integer moduleId);

    /** FK-safe cleanup: lessons must be removed before their module (lessons.module_id NO ACTION). */
    void deleteByModule_ModuleId(Integer moduleId);

    /** Remove all lessons of a course (before deleting its modules). */
    void deleteByModule_Course_CourseId(Integer courseId);
}
