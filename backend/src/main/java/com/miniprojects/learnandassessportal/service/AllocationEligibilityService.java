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
import java.util.Objects;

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

        Course course = resolveCourse(request.getCourseId());
        CourseLevel level = resolveLevel(request.getLevelId(), course);
        Assessment assessment = resolveAssessment(request.getAssessmentId(), course);

        // Check for duplicate eligibility (null-safe across the nullable
        // course/level/assessment selectors — "All Courses" style rows match on null).
        if (eligibilityRepository.existsDuplicate(
                allocationId,
                course != null ? course.getCourseId() : null,
                level != null ? level.getLevelId() : null,
                assessment != null ? assessment.getAssessmentId() : null)) {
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
    public AllocationEligibility updateEligibility(Long allocationId, Long eligibilityId, AllocationEligibilityRequest request) {
        AllocationEligibility eligibility = eligibilityRepository.findById(eligibilityId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Eligibility not found"));
        if (!eligibility.getAllocation().getAllocationId().equals(allocationId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Eligibility does not belong to the specified allocation");
        }

        Course course = resolveCourse(request.getCourseId());
        CourseLevel level = resolveLevel(request.getLevelId(), course);
        Assessment assessment = resolveAssessment(request.getAssessmentId(), course);

        // Duplicate check that excludes this very row being edited.
        boolean duplicate = eligibilityRepository.existsDuplicate(
                allocationId,
                course != null ? course.getCourseId() : null,
                level != null ? level.getLevelId() : null,
                assessment != null ? assessment.getAssessmentId() : null);
        if (duplicate
                && !(Objects.equals(eligibility.getCourse() != null ? eligibility.getCourse().getCourseId() : null,
                            course != null ? course.getCourseId() : null)
                    && Objects.equals(eligibility.getLevel() != null ? eligibility.getLevel().getLevelId() : null,
                            level != null ? level.getLevelId() : null)
                    && Objects.equals(eligibility.getAssessment() != null ? eligibility.getAssessment().getAssessmentId() : null,
                            assessment != null ? assessment.getAssessmentId() : null))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This eligibility mapping already exists");
        }

        eligibility.setCourse(course);
        eligibility.setLevel(level);
        eligibility.setAssessment(assessment);
        return eligibilityRepository.save(eligibility);
    }

    private Course resolveCourse(Integer courseId) {
        if (courseId == null) return null;
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
    }

    private CourseLevel resolveLevel(Long levelId, Course course) {
        if (levelId == null) return null;
        CourseLevel level = levelRepository.findById(levelId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Level not found"));
        if (course != null && !level.getCourse().getCourseId().equals(course.getCourseId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Level does not belong to the specified course");
        }
        return level;
    }

    private Assessment resolveAssessment(Long assessmentId, Course course) {
        if (assessmentId == null) return null;
        Assessment assessment = assessmentRepository.findById(assessmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Assessment not found"));
        if (course != null && assessment.getCourse() != null
                && !assessment.getCourse().getCourseId().equals(course.getCourseId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Assessment does not belong to the specified course");
        }
        return assessment;
    }

    @Transactional
    public void removeEligibility(Long eligibilityId) {
        AllocationEligibility eligibility = eligibilityRepository.findById(eligibilityId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Eligibility not found"));
        eligibilityRepository.delete(eligibility);
    }
}
