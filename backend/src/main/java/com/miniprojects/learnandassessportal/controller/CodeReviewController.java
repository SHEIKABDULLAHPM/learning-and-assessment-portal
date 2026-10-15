package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.service.CodeReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/code-reviews")
@RequiredArgsConstructor
public class CodeReviewController {

    private final CodeReviewService codeReviewService;

    @PostMapping
    public ResponseEntity<CodeReviewResponse> createReviewQuery(
            @RequestBody CreateCodeReviewRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        CodeReviewResponse response = codeReviewService.createReviewQuery(request, userDetails.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/student")
    public ResponseEntity<List<CodeReviewResponse>> getStudentReviews(
            @AuthenticationPrincipal UserDetails userDetails) {
        List<CodeReviewResponse> reviews = codeReviewService.getStudentReviews(userDetails.getUsername());
        return ResponseEntity.ok(reviews);
    }

    @GetMapping("/instructor")
    public ResponseEntity<List<CodeReviewResponse>> getInstructorReviews(
            @AuthenticationPrincipal UserDetails userDetails) {
        List<CodeReviewResponse> reviews = codeReviewService.getInstructorReviews(userDetails.getUsername());
        return ResponseEntity.ok(reviews);
    }

    @GetMapping("/options")
    public ResponseEntity<CodeReviewOptionsResponse> getOptions(
            @AuthenticationPrincipal UserDetails userDetails) {
        CodeReviewOptionsResponse options = codeReviewService.getOptions(userDetails.getUsername());
        return ResponseEntity.ok(options);
    }

    @GetMapping("/{id}")
    public ResponseEntity<CodeReviewResponse> getReviewDetail(
            @PathVariable("id") Long id,
            @AuthenticationPrincipal UserDetails userDetails) {
        CodeReviewResponse response = codeReviewService.getReviewDetail(id, userDetails.getUsername());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{id}/messages")
    public ResponseEntity<CodeReviewMessageDTO> addMessage(
            @PathVariable("id") Long id,
            @RequestBody AddCodeReviewMessageRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        CodeReviewMessageDTO message = codeReviewService.addMessage(id, request, userDetails.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(message);
    }

    @PostMapping("/{id}/solution")
    public ResponseEntity<CodeReviewResponse> submitInstructorSolution(
            @PathVariable("id") Long id,
            @RequestBody SendInstructorSolutionRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        CodeReviewResponse response = codeReviewService.submitInstructorSolution(id, request, userDetails.getUsername());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/solution")
    public ResponseEntity<CodeReviewResponse> submitInstructorSolutionDirect(
            @RequestBody SendInstructorSolutionRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        CodeReviewResponse response = codeReviewService.submitInstructorSolution(request.getReviewId(), request, userDetails.getUsername());
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<CodeReviewResponse> updateStatus(
            @PathVariable("id") Long id,
            @RequestBody UpdateCodeReviewStatusRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        CodeReviewResponse response = codeReviewService.updateStatus(id, request.getStatus(), userDetails.getUsername());
        return ResponseEntity.ok(response);
    }
}
