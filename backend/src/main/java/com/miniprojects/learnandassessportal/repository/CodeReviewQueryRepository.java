package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CodeReviewQuery;
import com.miniprojects.learnandassessportal.model.CodeReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CodeReviewQueryRepository extends JpaRepository<CodeReviewQuery, Long> {

    List<CodeReviewQuery> findByStudent_EmailOrderByCreatedAtDesc(String studentEmail);

    List<CodeReviewQuery> findByStudent_UserIdOrderByCreatedAtDesc(Integer studentId);

    @Query("SELECT cr FROM CodeReviewQuery cr " +
           "WHERE cr.instructor.userId = :instructorId " +
           "   OR (cr.course IS NOT NULL AND cr.course.instructor.userId = :instructorId) " +
           "   OR (cr.instructor IS NULL AND cr.course IS NULL) " +
           "ORDER BY cr.createdAt DESC")
    List<CodeReviewQuery> findRelevantForInstructor(@Param("instructorId") Integer instructorId);

    List<CodeReviewQuery> findAllByOrderByCreatedAtDesc();

    long countByStudent_EmailAndStatus(String studentEmail, CodeReviewStatus status);

    @Query("SELECT COUNT(cr) FROM CodeReviewQuery cr " +
           "WHERE (cr.instructor.userId = :instructorId " +
           "   OR (cr.course IS NOT NULL AND cr.course.instructor.userId = :instructorId) " +
           "   OR (cr.instructor IS NULL AND cr.course IS NULL)) " +
           "AND cr.status = :status")
    long countRelevantForInstructorByStatus(@Param("instructorId") Integer instructorId, @Param("status") CodeReviewStatus status);
}
