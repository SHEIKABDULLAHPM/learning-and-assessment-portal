package com.miniprojects.learnandassessportal.dto;

import lombok.Data;

@Data
public class AllocationEligibilityRequest {
    /** Course ID this allocation is eligible for. Null = all courses. */
    private Integer courseId;

    /** Level ID this allocation is eligible for. Null = all levels within the course. */
    private Long levelId;

    /** Assessment ID this allocation is eligible for. Null = all assessments within the level. */
    private Long assessmentId;
}
