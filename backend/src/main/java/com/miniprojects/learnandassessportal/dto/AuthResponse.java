package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {
    private String message;
    private String role;
    private String token;
    private Integer userId;

    // Keep backward-compatible constructor
    public AuthResponse(String message, String role, String token) {
        this.message = message;
        this.role = role;
        this.token = token;
    }
}
