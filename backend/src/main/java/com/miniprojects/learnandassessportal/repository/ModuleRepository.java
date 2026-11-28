package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.Module;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ModuleRepository extends JpaRepository<Module, Integer> {
    @EntityGraph(attributePaths = {"level", "lessons"})
    List<Module> findByCourse_CourseIdOrderByModuleOrderAsc(Integer courseId);

    @EntityGraph(attributePaths = {"level", "lessons"})
    List<Module> findByCourse_Instructor_EmailOrderByModuleOrderAsc(String instructorEmail);

    List<Module> findByLevel_LevelId(Long levelId);

    /** NO ACTION FK guard: a level that still owns modules cannot be deleted. */
    long countByLevel_LevelId(Long levelId);

    void deleteByCourse_CourseId(Integer courseId);
}
