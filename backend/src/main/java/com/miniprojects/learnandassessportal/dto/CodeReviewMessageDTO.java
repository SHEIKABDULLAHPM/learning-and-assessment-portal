package com.miniprojects.learnandassessportal.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodeReviewMessageDTO {
    private Long id;
    private Integer senderId;
    private String senderName;
    private String senderEmail;
    private String senderRole;
    private String senderAvatarUrl;
    private String message;
    private String codeSnippet;
    private LocalDateTime createdAt;
}
