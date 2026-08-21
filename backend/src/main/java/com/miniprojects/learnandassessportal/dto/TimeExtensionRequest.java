package com.miniprojects.learnandassessportal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TimeExtensionRequest {
    @NotNull(message = "Extension minutes is required")
    @Positive(message = "Extension minutes must be positive")
    private Integer extensionMinutes;

    @NotBlank(message = "Reason is required for time extension")
    private String reason;

    // Optional: specify the student if granting on behalf of another (admin/instructor)
    private Integer userId;

    // Optional: for slot-level extension, the slot ID to extend all active attempts in
    private Long slotId;
}