package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.CodeReviewQuery;
import com.miniprojects.learnandassessportal.model.CodeReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CodeReviewQueryRepository extends JpaRepository<CodeReviewQuery, Long> {

    /** Code-review queries reference both parties with NO ACTION keys. */
    void deleteByStudent_UserId(Integer userId);
    void deleteByInstructor_UserId(Integer userId);

    List<CodeReviewQuery> findByStudent_EmailOrderByCreatedAtDesc(String studentEmail);

    List<CodeReviewQuery> findByStudent_UserIdOrderByCreatedAtDesc(Integer studentId);

    @Query("SELECT cr FROM CodeReviewQuery cr " +
           "WHERE cr.instructor.userId = :instructorId " +
           "   OR (cr.course IS NOT NULL AND cr.course.instructor.userId = :instructorId) " +
           "   OR (cr.assessment IS NOT NULL AND cr.assessment.instructor.userId = :instructorId) " +
           "   OR (cr.course IS NOT NULL AND cr.course.instructor.role = com.miniprojects.learnandassessportal.model.User.Role.ADMIN) " +
           "   OR (cr.instructor IS NOT NULL AND cr.instructor.role = com.miniprojects.learnandassessportal.model.User.Role.ADMIN) " +
           "ORDER BY cr.createdAt DESC")
    List<CodeReviewQuery> findRelevantForInstructor(@Param("instructorId") Integer instructorId);

    List<CodeReviewQuery> findAllByOrderByCreatedAtDesc();

    long countByStudent_EmailAndStatus(String studentEmail, CodeReviewStatus status);

    @Query("SELECT COUNT(cr) FROM CodeReviewQuery cr " +
           "WHERE (cr.instructor.userId = :instructorId " +
           "   OR (cr.course IS NOT NULL AND cr.course.instructor.userId = :instructorId) " +
           "   OR (cr.assessment IS NOT NULL AND cr.assessment.instructor.userId = :instructorId) " +
           "   OR (cr.course IS NOT NULL AND cr.course.instructor.role = com.miniprojects.learnandassessportal.model.User.Role.ADMIN) " +
           "   OR (cr.instructor IS NOT NULL AND cr.instructor.role = com.miniprojects.learnandassessportal.model.User.Role.ADMIN)) " +
           "AND cr.status = :status")
    long countRelevantForInstructorByStatus(@Param("instructorId") Integer instructorId, @Param("status") CodeReviewStatus status);
}
