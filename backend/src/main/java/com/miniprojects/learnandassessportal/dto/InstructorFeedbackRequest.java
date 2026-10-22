package com.miniprojects.learnandassessportal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class InstructorFeedbackRequest {
    /** The result the feedback belongs to. Required. */
    @NotNull(message = "resultId is required")
    private Long resultId;

    /** The instructor's feedback. Required. */
    @NotBlank(message = "feedback is required")
    private String feedback;
}
