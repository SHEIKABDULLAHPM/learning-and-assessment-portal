package com.miniprojects.learnandassessportal.repository;

import com.miniprojects.learnandassessportal.model.AllocationEligibility;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AllocationEligibilityRepository extends JpaRepository<AllocationEligibility, Long> {

    List<AllocationEligibility> findByAllocation_AllocationId(Long allocationId);

    void deleteByAllocation_AllocationId(Long allocationId);

    void deleteByAssessment_AssessmentId(Long assessmentId);

    boolean existsByAllocation_AllocationIdAndCourse_CourseIdAndLevel_LevelIdAndAssessment_AssessmentId(
            Long allocationId, Integer courseId, Long levelId, Long assessmentId);
}
