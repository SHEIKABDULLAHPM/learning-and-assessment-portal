package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.LessonProgressRequest;
import com.miniprojects.learnandassessportal.service.LessonProgressService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.util.List;

@RestController
@RequestMapping("/api")
public class LessonProgressController {

    @Autowired
    private LessonProgressService lessonProgressService;

    /** Completed lesson IDs for the authenticated user within a course. */
    @GetMapping("/courses/{courseId}/lesson-progress")
    public ResponseEntity<List<Long>> getLessonProgress(
            @PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(lessonProgressService.getCompletedLessonIds(courseId, userDetails.getUsername()));
    }

    /** Toggle completion for one lesson; returns the updated completed set for the course. */
    @PutMapping("/lessons/{lessonId}/progress")
    public ResponseEntity<List<Long>> setLessonProgress(
            @PathVariable Long lessonId,
            @RequestBody LessonProgressRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return ResponseEntity.ok(lessonProgressService.setCompleted(lessonId, request.isCompleted(), userDetails.getUsername()));
    }
}
