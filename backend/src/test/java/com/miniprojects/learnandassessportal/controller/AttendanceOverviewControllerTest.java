package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.service.AssessmentAttendanceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;

/**
 * The cross-course roll-call is a WIDENED read: it aggregates every assessment the caller
 * owns. That makes it the most dangerous attendance surface, because a scoping mistake
 * leaks many students' names and marks at once instead of one 403.
 *
 * <p>So the contract is pinned here:</p>
 * <ul>
 *   <li>instructor/admin only — a student must never be able to read the cohort list;</li>
 *   <li>scoped by the caller's own identity — a request parameter may only NARROW that
 *       scope (the optional course/level filters), never stand in for it;</li>
 *   <li>GET-only — marking must keep going through the owner-checked per-assessment
 *       endpoint, so there is exactly one write path to audit;</li>
 *   <li>mounted off the assessment path, because it has no assessment in it.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class AttendanceOverviewControllerTest {

    @Mock private AssessmentAttendanceService attendanceService;

    @InjectMocks private AttendanceOverviewController controller;

    private static UserDetails instructor() {
        return User.withUsername("owner@example.com").password("n/a")
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_INSTRUCTOR"))
                .build();
    }

    @Test
    void scopeComesFromThePrincipalNeverFromTheRequest() {
        // The course/level ids travel as NARROWING filters alongside the principal; the
        // principal still decides which assessments are eligible for narrowing. A crafted
        // id can shrink the sheet to rows the caller owns, never surface someone else's.
        controller.getOverview(999, 4242L, instructor());

        verify(attendanceService).getAttendanceOverview("owner@example.com", 999, 4242L);
    }

    @Test
    void theEndpointTakesNoPathVariableOrQueryIdentity() {
        Method m = Arrays.stream(AttendanceOverviewController.class.getDeclaredMethods())
                .filter(x -> x.isAnnotationPresent(GetMapping.class))
                .findFirst().orElseThrow();

        Class<?>[] params = m.getParameterTypes();
        assertEquals(3, params.length,
                "the overview takes the authenticated principal plus two optional filters");
        assertEquals(UserDetails.class, params[2], "identity must come from the principal last");
        assertEquals(Integer.class, params[0], "course filter must be a narrowing id, not an identity");
        assertEquals(Long.class, params[1], "level filter must be a narrowing id, not an identity");

        // Neither filter may become an identity carrier: both must be optional request
        // params (no path variable on this controller, and no required identity param).
        assertFalse(Arrays.stream(m.getParameters())
                        .anyMatch(p -> p.isAnnotationPresent(
                                org.springframework.web.bind.annotation.PathVariable.class)),
                "a path variable on the overview would let an id be mistaken for scope");
        for (int i = 0; i < 2; i++) {
            org.springframework.web.bind.annotation.RequestParam rp =
                    m.getParameters()[i].getAnnotation(
                            org.springframework.web.bind.annotation.RequestParam.class);
            assertTrue(rp != null && !rp.required(),
                    "filters must stay optional request params, so an unfiltered call keeps "
                            + "the original principal-only scope");
        }
    }

    @Test
    void onlyInstructorOrAdminMayReadTheOverview() throws Exception {
        Method m = AttendanceOverviewController.class
                .getDeclaredMethod("getOverview", Integer.class, Long.class, UserDetails.class);
        String rule = m.getAnnotation(PreAuthorize.class).value();

        assertTrue(rule.contains("INSTRUCTOR") && rule.contains("ADMIN"),
                "overview must be INSTRUCTOR/ADMIN, was: " + rule);
        assertFalse(rule.contains("STUDENT"),
                "a student must never read the cohort list, was: " + rule);
    }

    /** Read-only by construction: an overview that could also mark would be a second write path. */
    @Test
    void theControllerExposesNoWriteVerb() {
        for (Method m : AttendanceOverviewController.class.getDeclaredMethods()) {
            if (m.isSynthetic()) continue;
            assertFalse(m.isAnnotationPresent(org.springframework.web.bind.annotation.PutMapping.class),
                    m.getName() + " must not expose a write verb");
            assertFalse(m.isAnnotationPresent(org.springframework.web.bind.annotation.PostMapping.class),
                    m.getName() + " must not expose a write verb");
            assertFalse(m.isAnnotationPresent(org.springframework.web.bind.annotation.DeleteMapping.class),
                    m.getName() + " must not expose a write verb");
        }
    }

    /** Kept off {@code /api/assessments/{id}} so a nullable path variable can never creep in. */
    @Test
    void itIsNotMountedUnderTheAssessmentPath() {
        RequestMapping rm = AttendanceOverviewController.class.getAnnotation(RequestMapping.class);
        assertEquals("/api/attendance", rm.value()[0]);
    }
}