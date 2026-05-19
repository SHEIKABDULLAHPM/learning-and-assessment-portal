package com.miniprojects.learnandassessportal.security;

import com.miniprojects.learnandassessportal.model.User;
import org.springframework.stereotype.Service;

import java.util.EnumSet;
import java.util.Set;

@Service
public class PermissionService {

    public Set<Permission> resolvePermissions(User.Role role) {
        if (role == null) {
            return Set.of();
        }

        return switch (role) {
            case ADMIN -> EnumSet.allOf(Permission.class);
            case INSTRUCTOR -> EnumSet.of(
                    Permission.COURSE_CREATE,
                    Permission.COURSE_EDIT,
                    Permission.COURSE_DELETE,
                    Permission.MODULE_EDIT,
                    Permission.ASSESSMENT_REVIEW,
                    Permission.PROCTOR_OVERRIDE,
                    Permission.PROCTOR_TERMINATE);
            case FACULTY -> EnumSet.of(
                    Permission.ASSESSMENT_REVIEW,
                    Permission.PROCTOR_OVERRIDE,
                    Permission.PROCTOR_TERMINATE);
            case STUDENT -> Set.of();
        };
    }
}
