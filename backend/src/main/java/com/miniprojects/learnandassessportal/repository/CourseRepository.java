package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.Course;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface CourseRepository extends JpaRepository<Course, Integer> {

    List<Course> findByInstructor_Email(String email);

    /** Courses owned by a specific user id — used to refuse deletion of a course owner (ADM-01). */
    List<Course> findByInstructor_UserId(Integer userId);

    long countByInstructor_UserId(Integer userId);

    /** Dashboard stat: owned courses, without hydrating them. */
    long countByInstructor_Email(String email);

    /** Courses with no instructor assigned yet. */
    List<Course> findByInstructorIsNull();

    @Modifying
    @Query("UPDATE Course c SET c.instructor = null WHERE c.instructor.userId = :userId")
    void updateInstructorNullByInstructorUserId(Integer userId);
}
