package com.miniprojects.learnandassessportal.service;

import com.miniprojects.learnandassessportal.dto.AllocationEligibilityRequest;
import com.miniprojects.learnandassessportal.model.*;
import com.miniprojects.learnandassessportal.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AllocationEligibilityService {

    private final AllocationEligibilityRepository eligibilityRepository;
    private final VenueAllocationRepository allocationRepository;
    private final CourseRepository courseRepository;
    private final CourseLevelRepository levelRepository;
    private final AssessmentRepository assessmentRepository;

    @Transactional(readOnly = true)
    public List<AllocationEligibility> listByAllocation(Long allocationId) {
        return eligibilityRepository.findByAllocation_AllocationId(allocationId);
    }

    @Transactional
    public AllocationEligibility addEligibility(Long allocationId, AllocationEligibilityRequest request) {
        VenueAllocation allocation = allocationRepository.findById(allocationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Venue allocation not found"));

        Course course = null;
        if (request.getCourseId() != null) {
            course = courseRepository.findById(request.getCourseId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        }

        CourseLevel level = null;
        if (request.getLevelId() != null) {
            level = levelRepository.findById(request.getLevelId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level not found"));
            if (course != null && !level.getCourse().getCourseId().equals(course.getCourseId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Level does not belong to the specified course");
            }
        }

        Assessment assessment = null;
        if (request.getAssessmentId() != null) {
            assessment = assessmentRepository.findById(request.getAssessmentId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
            if (course != null && assessment.getCourse() != null
                    && !assessment.getCourse().getCourseId().equals(course.getCourseId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assessment does not belong to the specified course");
            }
        }

        // Check for duplicate eligibility
        boolean exists = eligibilityRepository
                .existsByAllocation_AllocationIdAndCourse_CourseIdAndLevel_LevelIdAndAssessment_AssessmentId(
                        allocationId,
                        course != null ? course.getCourseId() : null,
                        level != null ? level.getLevelId() : null,
                        assessment != null ? assessment.getAssessmentId() : null);
        if (exists) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This eligibility mapping already exists");
        }

        AllocationEligibility eligibility = AllocationEligibility.builder()
                .allocation(allocation)
                .course(course)
                .level(level)
                .assessment(assessment)
                .build();
        return eligibilityRepository.save(eligibility);
    }

    @Transactional
    public void removeEligibility(Long eligibilityId) {
        AllocationEligibility eligibility = eligibilityRepository.findById(eligibilityId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Eligibility not found"));
        eligibilityRepository.delete(eligibility);
    }
}
