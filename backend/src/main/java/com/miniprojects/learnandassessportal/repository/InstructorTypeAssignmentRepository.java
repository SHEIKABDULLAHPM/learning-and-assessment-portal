package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.InstructorTypeAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InstructorTypeAssignmentRepository extends JpaRepository<InstructorTypeAssignment, Long> {
    List<InstructorTypeAssignment> findByUser_UserId(Integer userId);
    void deleteByUser_UserId(Integer userId);
    void deleteByType_TypeId(Long typeId);
    boolean existsByUser_UserIdAndType_TypeId(Integer userId, Long typeId);
    boolean existsByUser_UserId(Integer userId);
}
