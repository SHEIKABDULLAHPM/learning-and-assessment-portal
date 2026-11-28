package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/student/analytics/overview")
    public Map<String, Object> studentOverview(@AuthenticationPrincipal UserDetails userDetails) {
        return analyticsService.getStudentOverview(userDetails == null ? null : userDetails.getUsername());
    }

    @GetMapping("/instructor/analytics/overview")
    public Map<String, Object> instructorOverview(@AuthenticationPrincipal UserDetails userDetails) {
        return analyticsService.getInstructorOverview(userDetails == null ? null : userDetails.getUsername());
    }

    @GetMapping("/admin/analytics/overview")
    public Map<String, Object> adminOverview() {
        return analyticsService.getAdminOverview();
    }
}

