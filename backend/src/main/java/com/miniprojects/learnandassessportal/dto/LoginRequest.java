package com.miniprojects.learnandassessportal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

/**
 * Credential for the unified login form. The identifier is resolved by
 * {@link com.miniprojects.learnandassessportal.service.AuthService AuthService}
 * as either an email address (contains '@') or a username (the user's authId,
 * e.g. "INSTRUCTOR3"). Accepts the legacy key "email" and the alternate key
 * "username" via {@link JsonAlias} so existing clients keep working.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginRequest {

    @NotBlank(message = "Email or username is required")
    @Size(max = 320, message = "Identifier is too long")
    @JsonAlias({ "email", "username" })
    private String identifier;

    @NotBlank(message = "Password is required")
    private String password;
}
