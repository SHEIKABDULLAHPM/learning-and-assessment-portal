package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.ModuleRequest;
import com.miniprojects.learnandassessportal.model.CourseLevel;
import com.miniprojects.learnandassessportal.model.Module;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.service.LevelProgressionService;
import com.miniprojects.learnandassessportal.service.ModuleService;
import com.miniprojects.learnandassessportal.security.AuthorizationPolicyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class ModuleController {

    private final ModuleService moduleService;
    private final AuthorizationPolicyService authorizationPolicyService;
    private final LevelProgressionService levelProgressionService;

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
        User currentUser = authorizationPolicyService.requireUser(userDetails.getUsername());
        if (currentUser.getRole() == User.Role.STUDENT) {
            // Repair progress rows for levels added after the student enrolled.
            // Without this reconciliation, the access filter would correctly
            // treat the new level as inaccessible and return an empty lesson list.
            levelProgressionService.ensureCourseProgress(courseId, currentUser.getUserId());
        }
        List<Module> modules = moduleService.getModulesByCourseId(courseId);
        if (currentUser.getRole() == User.Role.STUDENT) {
            // Draft and archived levels are instructor workflow states and must
            // not leak into the student curriculum. Published status is the
            // source of truth for when level-linked modules become visible.
            modules.removeIf(module -> module.getLevel() != null
                    && module.getLevel().getStatus() != CourseLevel.LevelStatus.PUBLISHED);
        }
        // Hide lesson content of locked modules from students (server-side unlock).
        // Level-linked modules are gated by level progression; legacy (level == null)
        // modules keep the old module-level sequential lock. Instructors/admins always
        // see all lessons.
        if (currentUser.getRole() == User.Role.STUDENT) {
            Integer studentId = currentUser.getUserId();
            for (Module module : modules) {
                if (module.getLevel() != null) {
                    if (!levelProgressionService.isLevelContentAccessible(studentId, module.getLevel().getLevelId())) {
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
