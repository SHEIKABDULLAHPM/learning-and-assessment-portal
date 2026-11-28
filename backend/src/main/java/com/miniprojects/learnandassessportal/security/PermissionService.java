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
            // ADMIN = platform administration and configuration only.
            // Enumerated explicitly rather than EnumSet.allOf(...) so a permission added
            // later is NEVER silently inherited by Admin. Deliberately excluded:
            //   PROCTOR_OVERRIDE / PROCTOR_TERMINATE - live proctoring and live monitoring
            //       are instructor-owned operational duties, not administration.
            //   ASSESSMENT_REVIEW - code review and instructor feedback are
            //       instructor-owned academic operations.
            // Admin still reaches assessment results and per-student reports through the
            // administrative report endpoints, which authorise by role, not by authority.
            case ADMIN -> EnumSet.of(
                    Permission.COURSE_CREATE,
                    Permission.COURSE_EDIT,
                    Permission.COURSE_DELETE,
                    Permission.MODULE_EDIT);
            case INSTRUCTOR -> EnumSet.of(
                    Permission.COURSE_CREATE,
                    Permission.COURSE_EDIT,
                    Permission.COURSE_DELETE,
                    Permission.MODULE_EDIT,
                    Permission.ASSESSMENT_REVIEW,
                    Permission.PROCTOR_OVERRIDE,
                    Permission.PROCTOR_TERMINATE);
            case STUDENT -> Set.of();
        };
    }
}
