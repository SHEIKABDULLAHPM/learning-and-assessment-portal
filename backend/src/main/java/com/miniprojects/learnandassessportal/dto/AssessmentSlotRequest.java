package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentSlotRequest {
    private LocalDate slotDate;
    private Integer slotIndex;
    private Integer userId;
    private String studentEmail;
    private String status;
}
