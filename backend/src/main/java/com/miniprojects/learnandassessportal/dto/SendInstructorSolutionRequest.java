package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SendInstructorSolutionRequest {
    private Long reviewId;
    private Long resultId;
    private String comments;
    private String solution;
}
