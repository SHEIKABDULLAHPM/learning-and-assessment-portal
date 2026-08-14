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
    void deleteByStudent_UserId(Integer userId);
    void deleteByCourse_CourseId(Integer courseId);
}
