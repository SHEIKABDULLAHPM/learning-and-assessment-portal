package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProfileUpdateRequest {
    private String fullName;
    private String phone;
    private String bio;
    private String department;
    private String avatarUrl;
    private String rollNumber;
    private String employeeId;
    private String program;
    private String year;
    private String semester;
    private String designation;
    private Boolean emailNotifications;
    private Boolean assessmentReminders;
    private Boolean courseUpdates;
}
