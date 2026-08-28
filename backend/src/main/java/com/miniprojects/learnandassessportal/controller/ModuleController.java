package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.ModuleRequest;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.service.LevelProgressionService;
import com.miniprojects.learnandassessportal.service.ModuleService;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api")
public class ModuleController {

    @Autowired
    private ModuleService moduleService;
    @Autowired
    private AuthorizationPolicyService authorizationPolicyService;
    @Autowired
    private LevelProgressionService levelProgressionService;

    @PostMapping("/courses/{courseId}/modules")
    public ResponseEntity<Module> createModule(
            @PathVariable Integer courseId,
            @RequestBody ModuleRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Module module = moduleService.createModule(courseId, request, userDetails.getUsername());
        return ResponseEntity.ok(module);
    }

    @GetMapping("/courses/{courseId}/modules")
    public ResponseEntity<List<Module>> getModulesByCourse(@PathVariable Integer courseId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        authorizationPolicyService.assertCourseAccess(courseId, userDetails.getUsername());
        List<Module> modules = moduleService.getModulesByCourseId(courseId);
        // Hide lesson content of locked modules from students (server-side unlock).
        // Level-linked modules are gated by level progression; legacy (level == null)
        // modules keep the old module-level sequential lock. Instructors/admins always
        // see all lessons.
        if (authorizationPolicyService.requireUser(userDetails.getUsername()).getRole() == User.Role.STUDENT) {
            for (Module module : modules) {
                if (module.getLevel() != null) {
                    try {
                        levelProgressionService.assertLevelContentAccessible(
                                authorizationPolicyService.requireUser(userDetails.getUsername()).getUserId(),
                                module.getLevel().getLevelId());
                    } catch (ResponseStatusException e) {
                        module.setLessons(new ArrayList<>());
                    }
                } else if (authorizationPolicyService.isStudentModuleLocked(module.getModuleId(), userDetails.getUsername())) {
                    module.setLessons(new ArrayList<>());
                }
            }
        }
        return ResponseEntity.ok(modules);
    }

    @GetMapping("/modules/{moduleId}")
    public ResponseEntity<Module> getModuleById(@PathVariable Integer moduleId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        authorizationPolicyService.assertModuleAccess(moduleId, userDetails.getUsername());
        Module module = moduleService.getModuleById(moduleId);
        return ResponseEntity.ok(module);
    }

    @PutMapping("/modules/{moduleId}")
    public ResponseEntity<Module> updateModule(
            @PathVariable Integer moduleId,
            @RequestBody ModuleRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Module updated = moduleService.updateModule(moduleId, request, userDetails.getUsername());
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/modules/{moduleId}")
    public ResponseEntity<String> deleteModule(
            @PathVariable Integer moduleId,
            @AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        moduleService.deleteModule(moduleId, userDetails.getUsername());
        return ResponseEntity.ok("Module deleted successfully");
    }
}
