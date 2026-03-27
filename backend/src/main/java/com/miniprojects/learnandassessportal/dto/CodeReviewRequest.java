package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CodeReviewRequest {
    private Long resultId;
    private String studentComment;
}
