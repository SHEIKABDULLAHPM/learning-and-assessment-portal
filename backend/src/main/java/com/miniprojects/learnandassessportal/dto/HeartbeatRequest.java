package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class HeartbeatRequest {
    private Long clientTimestamp;
    private String networkState;
    private String deviceState;
}
