<<<<<<< Updated upstream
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
    private String authId;
    private Boolean concurrentLoginDetected;
    private Integer revokedSessions;

    public AuthResponse(String message, String role, String token) {
        this.message = message;
        this.role = role;
        this.token = token;
    }
}
=======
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
    private String authId;
    private Boolean concurrentLoginDetected;
    private Integer revokedSessions;

    public AuthResponse(String message, String role, String token) {
        this.message = message;
        this.role = role;
        this.token = token;
    }
}
>>>>>>> Stashed changes
