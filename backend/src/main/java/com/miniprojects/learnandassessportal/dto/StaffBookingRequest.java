package com.miniprojects.learnandassessportal.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * An instructor placing a booking on a student's behalf.
 *
 * <p>The student is identified by id (what the roster already carries) or by email (what an
 * instructor actually types); exactly one of the two must be present. The slot is a time
 * window id — venue/lane allocation stays the backend's decision, exactly as it is for the
 * student's own booking, so staff never hand out a specific seat.</p>
 *
 * <p>No student identity is trusted from the token here: this endpoint is staff-only and
 * owner-gated on the assessment, and the target student is resolved from the body and
 * validated to be a STUDENT account before any booking is placed.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffBookingRequest {

    private Integer studentId;

    private String studentEmail;

    @NotNull(message = "slotId is required")
    private Long slotId;
}
