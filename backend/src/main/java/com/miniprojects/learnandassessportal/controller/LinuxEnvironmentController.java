package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.LinuxEnvironmentService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/**
 * Linux assessment environment endpoints. The student's terminal talks to
 * these to start their isolated environment, execute commands, check status
 * and stop (clean up) the environment.
 */
@RestController
@RequestMapping("/api/linux-env")
public class LinuxEnvironmentController {

    @Autowired
    private LinuxEnvironmentService linuxEnvironmentService;

    @Autowired
    private UserRepository userRepository;

    @PostMapping("/{assessmentId}/start")
    public ResponseEntity<Map<String, Object>> start(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(
                linuxEnvironmentService.ensureEnvironment(assessmentId, resolveStudentId(userDetails)));
    }

    @PostMapping("/{assessmentId}/exec")
    public ResponseEntity<Map<String, Object>> exec(
            @PathVariable Long assessmentId,
            @RequestBody(required = false) Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails) {
        String command = body == null ? null : body.get("command");
        return ResponseEntity.ok(
                linuxEnvironmentService.executeCommand(assessmentId, resolveStudentId(userDetails), command));
    }

    @GetMapping("/{assessmentId}/status")
    public ResponseEntity<Map<String, Object>> status(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(
                linuxEnvironmentService.getStatus(assessmentId, resolveStudentId(userDetails)));
    }

    @PostMapping("/{assessmentId}/stop")
    public ResponseEntity<Map<String, Object>> stop(
            @PathVariable Long assessmentId,
            @AuthenticationPrincipal UserDetails userDetails) {
        linuxEnvironmentService.stopEnvironment(assessmentId, resolveStudentId(userDetails));
        return ResponseEntity.ok(Map.of("stopped", true));
    }

    private Integer resolveStudentId(UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (user.getRole() != User.Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Student role required");
        }
        return user.getUserId();
    }
}
