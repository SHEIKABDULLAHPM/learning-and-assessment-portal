package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CourseEnrollment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CourseEnrollmentRepository extends JpaRepository<CourseEnrollment, Long> {
    List<CourseEnrollment> findByStudent_UserId(Integer userId);
    List<CourseEnrollment> findByCourse_CourseId(Integer courseId);
    Optional<CourseEnrollment> findByCourse_CourseIdAndStudent_UserId(Integer courseId, Integer userId);
    boolean existsByCourse_CourseIdAndStudent_UserId(Integer courseId, Integer userId);
    long countByCourse_CourseId(Integer courseId);

    /**
     * Dashboard stat: enrollments across a set of courses, without loading a row per
     * enrollment (the previous implementation streamed every enrollment and de-duplicated
     * students in memory).
     */
    @org.springframework.data.jpa.repository.Query(
            "SELECT COUNT(e) FROM CourseEnrollment e WHERE e.course.courseId IN :courseIds")
    long countByCourseIds(@org.springframework.data.repository.query.Param("courseIds") java.util.Collection<Integer> courseIds);

    /**
     * Distinct students enrolled across a set of courses. One student enrolled in three of
     * the instructor's courses counts once, which is what "Students" on the dashboard means.
     */
    @org.springframework.data.jpa.repository.Query(
            "SELECT COUNT(DISTINCT e.student.userId) FROM CourseEnrollment e "
                    + "WHERE e.course.courseId IN :courseIds")
    long countDistinctStudentsByCourseIds(
            @org.springframework.data.repository.query.Param("courseIds") java.util.Collection<Integer> courseIds);

    /** Enrollments completed end-to-end (dashboard completion metric, ADM-12). */
    long countByCompletedTrue();
    void deleteByStudent_UserId(Integer userId);
    void deleteByCourse_CourseId(Integer courseId);
}
