package com.miniprojects.learnandassessportal.dto;

import lombok.Data;

@Data
public class StudentBookingRequest {
    /** The booking slot ID the student wants to book. */
    private Long slotId;

    /** The assessment the student is booking for. */
    private Long assessmentId;
}
