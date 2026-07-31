package com.miniprojects.learnandassessportal.dto;

import com.miniprojects.learnandassessportal.model.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProfileResponse {
    private Integer userId;
    private String fullName;
    private String email;
    private String authId;
    private String role;
    private String accountStatus;
    private LocalDateTime createdAt;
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

    // Role-specific stats
    private Boolean emailNotifications;
    private Boolean assessmentReminders;
    private Boolean courseUpdates;

    private Long enrolledCoursesCount;
    private Long completedAssessmentsCount;
    private Long quizAttemptsCount;
    private Long coursesTaughtCount;
    private Long assessmentsCreatedCount;
    private Long totalUsersCount;
    private Long totalCoursesCount;
    private Long totalAssessmentsCount;

    public static ProfileResponse fromUser(User user) {
        return ProfileResponse.builder()
                .userId(user.getUserId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .authId(user.getAuthId())
                .role(user.getRole().name())
                .accountStatus(user.getAccountStatus().name())
                .createdAt(user.getCreatedAt())
                .phone(user.getPhone())
                .bio(user.getBio())
                .department(user.getDepartment())
                .avatarUrl(user.getAvatarUrl())
                .rollNumber(user.getRollNumber())
                .employeeId(user.getEmployeeId())
                .program(user.getProgram())
                .year(user.getYear())
                .semester(user.getSemester())
                .designation(user.getDesignation())
                .emailNotifications(user.getEmailNotifications())
                .assessmentReminders(user.getAssessmentReminders())
                .courseUpdates(user.getCourseUpdates())
                .build();
    }
}
