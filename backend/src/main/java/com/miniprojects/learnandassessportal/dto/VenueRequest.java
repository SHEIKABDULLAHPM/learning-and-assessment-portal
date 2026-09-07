package com.miniprojects.learnandassessportal.dto;

import lombok.Data;

@Data
public class VenueRequest {
    private String name;
    private Integer physicalCapacity;
    private Integer priority;
    private Boolean enabled;
}
