package com.miniprojects.learnandassessportal.dto;

import lombok.Data;

@Data
public class VenueAllocationRequest {
    private Long venueId;
    private String name;
    private Integer capacity;
    private Integer priority;
    private Boolean enabled;
}
