package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodeReviewOptionsResponse {

    @Builder.Default
    private List<CourseOption> courses = new ArrayList<>();

    @Builder.Default
    private List<InstructorOption> instructors = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CourseOption {
        private Integer courseId;
        private String title;
        private Integer instructorId;
        private String instructorName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InstructorOption {
        private Integer instructorId;
        private String name;
        private String email;
        private String department;
    }
}
