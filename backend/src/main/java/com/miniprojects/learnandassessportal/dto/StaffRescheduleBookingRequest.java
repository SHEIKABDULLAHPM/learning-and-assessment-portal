package com.miniprojects.learnandassessportal.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Moving an existing student booking onto another time window.
 *
 * <p>Only the destination is client-supplied. The booking being moved is identified by the
 * path, ownership of its assessment is asserted server-side, and everything else about the
 * move — released seat, taken seat, venue lane, student overlap, slot eligibility, timing —
 * is re-derived from the database.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StaffRescheduleBookingRequest {

    @NotNull(message = "slotId is required")
    private Long slotId;
}
