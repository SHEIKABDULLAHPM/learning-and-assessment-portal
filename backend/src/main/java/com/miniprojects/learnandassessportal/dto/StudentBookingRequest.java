package com.miniprojects.learnandassessportal.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StudentBookingRequest {
    /** The booking slot ID the student wants to book. */
    @NotNull(message = "slotId is required")
    private Long slotId;

    /** The assessment the student is booking for. */
    @NotNull(message = "assessmentId is required")
    private Long assessmentId;
}
