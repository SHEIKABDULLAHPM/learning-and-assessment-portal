package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.Course;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.util.List;

public interface CourseRepository extends JpaRepository<Course, Integer> {

    List<Course> findByInstructor_Email(String email);

    /** Courses with no instructor assigned yet. */
    List<Course> findByInstructorIsNull();

    @Modifying
    @Query("UPDATE Course c SET c.instructor = null WHERE c.instructor.userId = :userId")
    void updateInstructorNullByInstructorUserId(Integer userId);
}
