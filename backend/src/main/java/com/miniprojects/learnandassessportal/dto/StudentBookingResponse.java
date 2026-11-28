package com.miniprojects.learnandassessportal.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class StudentBookingResponse {
    private Long bookingId;
    private Long slotId;
    private Long assessmentId;

    @JsonProperty("encryptedId")
    public String getEncryptedId() {
        return UrlEncryptionService.encryptAssessmentStatic(this.assessmentId);
    }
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
