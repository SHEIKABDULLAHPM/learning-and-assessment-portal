package com.miniprojects.learnandassessportal.dto;

import com.miniprojects.learnandassessportal.model.CodeReviewStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateCodeReviewStatusRequest {
    private CodeReviewStatus status;
}
