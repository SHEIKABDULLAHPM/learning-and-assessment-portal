package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.Assessment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AssessmentRepository extends JpaRepository<Assessment, Long> {
    List<Assessment> findByInstructor_EmailOrderByScheduledAtDesc(String email);
    List<Assessment> findByCourse_CourseIdOrderByScheduledAtDesc(Integer courseId);
    List<Assessment> findByStatusOrderByScheduledAtAsc(Assessment.AssessmentStatus status);
    List<Assessment> findAllByOrderByScheduledAtDesc();
    java.util.Optional<Assessment> findFirstByCourse_CourseIdOrderByCreatedAtDesc(Integer courseId);
    void deleteByCourse_CourseId(Integer courseId);
    java.util.Optional<Assessment> findByLevel_LevelId(Long levelId);
    List<Assessment> findByCategory_CategoryId(Long categoryId);
    List<Assessment> findByType_TypeId(Long typeId);

    /**
     * Serializes concurrent bookings (and other write transactions) against the
     * SAME assessment row. bookSlot takes this lock before its capacity/
     * active-booking reads and the slot INSERT, so simultaneous bookers are
     * serialized and the capacity checks always see committed state.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Assessment a where a.assessmentId = :assessmentId")
    java.util.Optional<Assessment> findByIdForUpdate(@Param("assessmentId") Long assessmentId);

    @Modifying
    @Query("UPDATE Assessment a SET a.instructor = null WHERE a.instructor.userId = :userId")
    void updateInstructorNullByInstructorUserId(Integer userId);
}
