package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.MarkAttendanceRequest;
import com.miniprojects.learnandassessportal.service.AssessmentAttendanceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

/**
 * The attendance role split, pinned structurally.
 *
 * <p>Attendance is the one piece of exam state a student must not be able to influence:
 * if a student can mark themselves PRESENT they skip the roll-call entirely, and if they
 * can mark themselves ABSENT they can grief the seat they are sitting in. The service
 * already owner-checks the instructor paths, and {@code SecurityConfig} already gates the
 * routes — but both of those are conventions a later edit can quietly undo, so the
 * contract is asserted here against the controller's own annotations and signatures.</p>
 *
 * <p>Two failure modes are specifically covered:</p>
 * <ul>
 *   <li>a write path appearing on a STUDENT-annotated method (self-declared attendance);</li>
 *   <li>a method starting to accept a caller-supplied student identity (the IDOR shape —
 *       "my status for <someone else>"). The student read must derive the student from the
 *       authenticated principal and nothing else.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class AssessmentAttendanceControllerAuthorizationTest {

    private static final Long ASSESSMENT_ID = 6098L;
    private static final String STUDENT = "student@example.com";
    private static final String INSTRUCTOR = "owner@example.com";
    private static final String ADMIN = "admin@example.com";

    @Mock private AssessmentAttendanceService attendanceService;

    @InjectMocks private AssessmentAttendanceController controller;

    // ─── the student read takes no identity from the request ───────────────────

    /**
     * The student endpoint must resolve the student from the authenticated principal. A
     * {@code userId}/{@code studentId} parameter here would be a direct IDOR: any student
     * could ask for (and thereby materialise an ABSENT row on) another student's seat.
     */
    @Test
    void studentStatusIsDerivedFromThePrincipalNotFromTheRequest() {
        controller.getMyAttendance(ASSESSMENT_ID, org.springframework.security.core.userdetails.User
                .withUsername(STUDENT).password("n/a").authorities(
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_STUDENT"))
                .build());

        // The service receives ONLY an assessment id and the caller's email -- never an id.
        verify(attendanceService).getMyAttendance(ASSESSMENT_ID, STUDENT);
    }

    /** The instructor roll-call is owner-scoped by the caller's own email. */
    @Test
    void instructorRollCallIsScopedToTheCallersOwnEmail() {
        controller.getAttendance(ASSESSMENT_ID, org.springframework.security.core.userdetails.User
                .withUsername(INSTRUCTOR).password("n/a").authorities(
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_INSTRUCTOR"))
                .build());

        verify(attendanceService).getAttendanceForAssessment(ASSESSMENT_ID, INSTRUCTOR);
    }

    /**
     * Marking is scoped to the caller too, so the owner check in the service has the
     * identity it needs. The audit actor is the caller, never a body field.
     */
    @Test
    void markingIsScopedToTheCallersOwnEmail() {
        MarkAttendanceRequest req = MarkAttendanceRequest.builder()
                .entries(List.of(MarkAttendanceRequest.Entry.builder()
                        .bookingId(9103L).status("PRESENT").build()))
                .build();

        controller.markAttendance(ASSESSMENT_ID, req, org.springframework.security.core.userdetails.User
                .withUsername(ADMIN).password("n/a").authorities(
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN"))
                .build());

        verify(attendanceService).markAttendance(eq(ASSESSMENT_ID), eq(req), eq(ADMIN));
    }

    // ─── the split is structural, not just conventional ────────────────────────

    @Test
    void controllerIsScopedUnderTheAssessmentPath() {
        RequestMapping rm = AssessmentAttendanceController.class.getAnnotation(RequestMapping.class);
        assertEquals(List.of("/api/assessments/{assessmentId}/attendance"), Arrays.asList(rm.value()),
                "attendance hangs off the assessment it belongs to");
    }

    /** Every endpoint is annotated; an unannotated method would fall through to the
     *  catch-all chain and inherit whatever the nearest matcher allows. */
    @Test
    void everyEndpointCarriesAnExplicitPreAuthorize() {
        for (Method m : AssessmentAttendanceController.class.getDeclaredMethods()) {
            if (m.isSynthetic() || m.getDeclaringClass() == Object.class) continue;
            if (!hasRequestMapping(m)) continue;
            assertTrue(m.isAnnotationPresent(PreAuthorize.class),
                    m.getName() + " must carry an explicit @PreAuthorize");
        }
    }

    /** The write path is INSTRUCTOR/ADMIN — a student can never mark a seat. */
    @Test
    void theOnlyWriteEndpointIsInstructorOrAdmin() {
        List<Method> writes = endpointsWithVerb(RequestMethod.PUT, RequestMethod.POST, RequestMethod.DELETE,
                RequestMethod.PATCH);

        assertEquals(1, writes.size(),
                "attendance must expose exactly ONE write endpoint, found: "
                        + writes.stream().map(m -> m.getName()).toList());
        Method write = writes.get(0);
        assertEquals("markAttendance", write.getName());
        String rule = write.getAnnotation(PreAuthorize.class).value();
        assertTrue(rule.contains("INSTRUCTOR") && rule.contains("ADMIN"),
                "the write path must be INSTRUCTOR/ADMIN, was: " + rule);
        assertFalse(rule.contains("STUDENT"),
                "the write path must never be open to STUDENT, was: " + rule);
    }

    /** The student read is STUDENT-only, so an instructor cannot self-serve a student view. */
    @Test
    void theStudentReadIsStudentOnly() throws Exception {
        Method read = AssessmentAttendanceController.class.getDeclaredMethod(
                "getMyAttendance", Long.class,
                org.springframework.security.core.userdetails.UserDetails.class);
        String rule = read.getAnnotation(PreAuthorize.class).value();

        assertTrue(rule.contains("STUDENT"), "my-status must require STUDENT, was: " + rule);
        assertFalse(rule.contains("INSTRUCTOR"),
                "my-status must not be an instructor alias, was: " + rule);
    }

    /**
     * The structural IDOR guard: no attendance method may accept a request-carried
     * student identity. Every such method must derive the student from the principal.
     */
    @Test
    void noAttendanceEndpointAcceptsACallerSuppliedStudentIdentity() {
        List<String> offenders = new ArrayList<>();

        for (Method m : AssessmentAttendanceController.class.getDeclaredMethods()) {
            if (!hasRequestMapping(m)) continue;
            String signature = m.getName() + Arrays.toString(m.getParameterTypes());
            boolean takesIdentity = Arrays.stream(m.getParameterTypes())
                    .anyMatch(t -> t.getSimpleName().toLowerCase().contains("studentid")
                            || t.getSimpleName().toLowerCase().contains("userid"));
            boolean derivesFromPrincipal = Arrays.stream(m.getParameterTypes())
                    .anyMatch(org.springframework.security.core.userdetails.UserDetails.class::isAssignableFrom);
            if (takesIdentity || !derivesFromPrincipal) offenders.add(signature);
        }

        assertTrue(offenders.isEmpty(),
                "attendance must derive the caller from the principal and never accept a "
                        + "request-supplied student id: " + offenders);
    }

    // ─── helpers ───────────────────────────────────────────────────────────────

    private static boolean hasRequestMapping(Method m) {
        return Arrays.stream(m.getAnnotations())
                .anyMatch(a -> isMappingAnnotation(a.annotationType()));
    }

    /**
     * Spring returns mapping annotations as JDK proxies, so they cannot be cast to
     * {@code RequestMapping}. Read {@code value()}/{@code method()} off the annotation
     * TYPE reflectively instead.
     */
    private static boolean isMappingAnnotation(Class<? extends java.lang.annotation.Annotation> t) {
        String n = t.getName();
        return n.equals("org.springframework.web.bind.annotation.RequestMapping")
                || n.equals("org.springframework.web.bind.annotation.GetMapping")
                || n.equals("org.springframework.web.bind.annotation.PutMapping")
                || n.equals("org.springframework.web.bind.annotation.PostMapping")
                || n.equals("org.springframework.web.bind.annotation.DeleteMapping")
                || n.equals("org.springframework.web.bind.annotation.PatchMapping");
    }

    private static RequestMethod[] declaredMethods(java.lang.annotation.Annotation a)
            throws ReflectiveOperationException {
        return (RequestMethod[]) a.annotationType().getMethod("method").invoke(a);
    }

    /**
     * The HTTP verb a mapping annotation declares. Composed annotations
     * ({@code @GetMapping}, {@code @PutMapping}, ...) have no {@code method()} member at
     * all -- the verb IS the annotation name -- while a plain {@code @RequestMapping} uses
     * an empty {@code method()} to mean "any verb".
     */
    private static RequestMethod[] verbOf(java.lang.annotation.Annotation a) throws ReflectiveOperationException {
        String simple = a.annotationType().getSimpleName();
        switch (simple) {
            case "GetMapping": return new RequestMethod[] { RequestMethod.GET };
            case "PutMapping": return new RequestMethod[] { RequestMethod.PUT };
            case "PostMapping": return new RequestMethod[] { RequestMethod.POST };
            case "DeleteMapping": return new RequestMethod[] { RequestMethod.DELETE };
            case "PatchMapping": return new RequestMethod[] { RequestMethod.PATCH };
            default: return declaredMethods(a);
        }
    }

    private static List<Method> endpointsWithVerb(RequestMethod... verbs) {
        List<Method> found = new ArrayList<>();
        for (Method m : AssessmentAttendanceController.class.getDeclaredMethods()) {
            if (!hasRequestMapping(m)) continue;
            for (var a : m.getAnnotations()) {
                if (!isMappingAnnotation(a.annotationType())) continue;
                RequestMethod[] declared;
                try {
                    declared = verbOf(a);
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError("unreadable mapping annotation " + a.annotationType(), e);
                }
                for (RequestMethod v : verbs) {
                    if (Arrays.asList(declared).contains(v)) found.add(m);
                }
            }
        }
        return found;
    }
}