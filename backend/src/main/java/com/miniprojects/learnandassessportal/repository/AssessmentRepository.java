<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.Assessment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AssessmentRepository extends JpaRepository<Assessment, Long> {
    List<Assessment> findByInstructor_EmailOrderByScheduledAtDesc(String email);
    List<Assessment> findByCourse_CourseIdOrderByScheduledAtDesc(Integer courseId);
    List<Assessment> findByStatusOrderByScheduledAtAsc(Assessment.AssessmentStatus status);
    List<Assessment> findAllByOrderByScheduledAtDesc();
    java.util.Optional<Assessment> findFirstByCourse_CourseIdOrderByCreatedAtDesc(Integer courseId);
    void deleteByCourse_CourseId(Integer courseId);
}
=======
package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.Assessment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AssessmentRepository extends JpaRepository<Assessment, Long> {
    List<Assessment> findByInstructor_EmailOrderByScheduledAtDesc(String email);
    List<Assessment> findByCourse_CourseIdOrderByScheduledAtDesc(Integer courseId);
    List<Assessment> findByStatusOrderByScheduledAtAsc(Assessment.AssessmentStatus status);
    List<Assessment> findAllByOrderByScheduledAtDesc();
    java.util.Optional<Assessment> findFirstByCourse_CourseIdOrderByCreatedAtDesc(Integer courseId);
    void deleteByCourse_CourseId(Integer courseId);
}
>>>>>>> Stashed changes
