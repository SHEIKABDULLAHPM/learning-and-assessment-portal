package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.CodeExecutionRequest;
import com.miniprojects.learnandassessportal.dto.CodeExecutionResponse;
import com.miniprojects.learnandassessportal.model.CodeExecution;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.repository.UserRepository;
import com.miniprojects.learnandassessportal.service.JDoodleService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/code")
public class CodeExecutionController {

    private final JDoodleService jdoodleService;
    private final UserRepository userRepository;

    public CodeExecutionController(JDoodleService jdoodleService, UserRepository userRepository) {
        this.jdoodleService = jdoodleService;
        this.userRepository = userRepository;
    }

    /**
     * Execute code via JDoodle API.
     * POST /api/code/execute
     * Body: { "sourceCode": "...", "language": "java", "stdin": "..." }
     */
    @PostMapping("/execute")
    public ResponseEntity<CodeExecutionResponse> executeCode(
            @Valid @RequestBody CodeExecutionRequest request,
            Authentication authentication) {

        Integer userId = null;
        if (authentication != null && authentication.getName() != null) {
            User user = userRepository.findByEmail(authentication.getName()).orElse(null);
            if (user != null) userId = user.getUserId();
        }

        CodeExecutionResponse result = jdoodleService.executeCode(request, userId);
        return ResponseEntity.ok(result);
    }

    /**
     * Get the list of supported programming languages.
     * GET /api/code/languages
     */
    @GetMapping("/languages")
    public ResponseEntity<Object> getLanguages() {
        return ResponseEntity.ok(jdoodleService.getSupportedLanguages());
    }

    /**
     * Check JDoodle API credits remaining.
     * GET /api/code/credits
     */
    @GetMapping("/credits")
    public ResponseEntity<Map<String, Object>> checkCredits() {
        return ResponseEntity.ok(jdoodleService.checkCredits());
    }

    /**
     * Get execution history for the authenticated user.
     * GET /api/code/history
     */
    @GetMapping("/history")
    public ResponseEntity<List<CodeExecution>> getHistory(Authentication authentication) {
        if (authentication == null) return ResponseEntity.ok(List.of());
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) return ResponseEntity.ok(List.of());
        return ResponseEntity.ok(jdoodleService.getHistory(user.getUserId()));
    }
}
