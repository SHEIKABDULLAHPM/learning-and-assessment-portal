package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class StudentBookingResponse {
    private Long bookingId;
    private Long slotId;
    private Long assessmentId;
    private String assessmentTitle;
    private String courseTitle;
    private String levelTitle;
    private LocalDateTime slotStartDateTime;
    private LocalDateTime slotEndDateTime;
    private Integer slotDurationMinutes;
    private String venueName;
    private String status;
    private LocalDateTime bookedAt;
    private String message;
}
