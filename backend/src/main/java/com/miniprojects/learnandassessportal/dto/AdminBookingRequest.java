package com.miniprojects.learnandassessportal.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request used by an administrator to create a booking for a student.
 *
 * <p>The assessment and slot identify the booking window and are mandatory. The target
 * student may be identified by either id or email; that relationship is validated by the
 * booking service after the request has passed basic validation.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminBookingRequest {

    @NotNull(message = "assessmentId is required")
    private Long assessmentId;

    @NotNull(message = "slotId is required")
    private Long slotId;

    private Integer studentId;

    private String studentEmail;
}
