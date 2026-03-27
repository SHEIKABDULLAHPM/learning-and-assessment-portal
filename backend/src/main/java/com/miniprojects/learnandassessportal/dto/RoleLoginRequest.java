package com.miniprojects.learnandassessportal.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RoleLoginRequest {

    @NotBlank(message = "Authentication ID is required")
    private String authId;

    @NotBlank(message = "Password is required")
    private String password;
}
