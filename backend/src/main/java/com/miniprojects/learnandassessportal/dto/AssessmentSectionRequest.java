package com.miniprojects.learnandassessportal.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AssessmentSectionRequest {
    private String title;
    private String description;
    private Long categoryId;
    private Long typeId;
    private Integer displayOrder;
    private String navigationMode; // FREE or SEQUENTIAL
    private Boolean enabled;
}
