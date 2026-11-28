package com.miniprojects.learnandassessportal.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.frameoptions.XFrameOptionsHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.miniprojects.learnandassessportal.security.AiIngestFilter;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final com.miniprojects.learnandassessportal.security.AiIngestFilter aiIngestFilter;
    private final com.miniprojects.learnandassessportal.security.UploadAccessFilter uploadAccessFilter;
    private final RequestLoggingFilter requestLoggingFilter;
    private final com.miniprojects.learnandassessportal.security.ProctoringBodySizeFilter proctoringBodySizeFilter;

    @org.springframework.beans.factory.annotation.Value("${cors.allowed-origins:http://localhost:*,http://127.0.0.1:*}")
    private String corsAllowedOrigins;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter,
            com.miniprojects.learnandassessportal.security.AiIngestFilter aiIngestFilter,
            com.miniprojects.learnandassessportal.security.UploadAccessFilter uploadAccessFilter,
            RequestLoggingFilter requestLoggingFilter,
            com.miniprojects.learnandassessportal.security.ProctoringBodySizeFilter proctoringBodySizeFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.aiIngestFilter = aiIngestFilter;
        this.uploadAccessFilter = uploadAccessFilter;
        this.requestLoggingFilter = requestLoggingFilter;
        this.proctoringBodySizeFilter = proctoringBodySizeFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .exceptionHandling(ex -> ex
                    .authenticationEntryPoint((request, response, authException) -> {
                        response.setContentType("application/json");
                        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                        response.getWriter().write("{\"message\":\"Authentication required\"}");
                    })
                    .accessDeniedHandler((request, response, accessDeniedException) -> {
                        response.setContentType("application/json");
                        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                        response.getWriter().write("{\"message\":\"You do not have permission to access this resource\"}");
                    })
                )
                .authorizeHttpRequests(auth -> auth
                    .requestMatchers(
                            "/api/auth/login",
                            "/api/auth/register",
                            "/api/auth/login/instructor",
                            "/api/auth/login/admin",
                            "/api/auth/forgot-password",
                            "/api/auth/reset-password",
                            "/api/auth/google",
                            "/api/auth/refresh",
                            "/api/auth/me",
                            "/api/auth/sessions",
                            "/api/auth/logout").permitAll()
                    .requestMatchers("/ws/**").permitAll()
                     .requestMatchers(HttpMethod.GET, "/uploads/**").authenticated()
                    // Student enrollment — must come before generic /api/courses/** rules
                    .requestMatchers(HttpMethod.POST, "/api/courses/*/enroll").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.DELETE, "/api/courses/*/enroll").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.GET, "/api/courses/my-enrollments").hasRole("STUDENT")
                    // Level-wise student learning & progression APIs — STUDENT only
                    .requestMatchers("/api/student/**").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.POST, "/api/courses").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/courses/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/courses/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/courses/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/courses/*/modules").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/modules/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/modules/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/modules/*/lessons/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/modules/*/lessons/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/modules/*/lessons/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/modules/*/quizzes/upload/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/modules/*/quizzes").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/modules/*/quizzes/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    // Server-side practice sessions (STU-A10). Declared BEFORE the
                    // instructor/admin blanket POST rule below, because Spring Security takes
                    // the first match and a student must be able to open/close their own
                    // session — the run/submit gate then requires one.
                    .requestMatchers(HttpMethod.POST, "/api/practice-problems/session/start", "/api/practice-problems/session/end").hasAnyRole("STUDENT", "INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/practice-problems/*/submit", "/api/practice-problems/*/run").hasAnyRole("STUDENT", "INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/practice-problems/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/practice-problems/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PATCH, "/api/practice-problems/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/practice-problems/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/assessments", "/api/assessments/ensure-for-course/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/assessments/*/settings", "/api/assessments/*/proctoring-policy", "/api/assessments/*/linux-marked-sheet", "/api/assessments/questions/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/assessments/*/result-settings").hasAnyRole("INSTRUCTOR", "ADMIN")
                    // Category passing criteria: instructor-owned configuration. Lives beside
                    // result-settings so the same role model applies (owner check in the service).
                    .requestMatchers(HttpMethod.PUT, "/api/assessments/*/category-criteria").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/assessments/*/result/publish", "/api/assessments/*/results/*/verdict").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/result-settings").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/category-criteria").hasAnyRole("INSTRUCTOR", "ADMIN")
                    // Per-student report and the per-question aggregate are instructor-only
                    // surfaces. They are owner-gated in the service; these matchers are
                    // defense in depth so a role regression can never reach them.
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/report", "/api/assessments/*/question-analysis").hasAnyRole("INSTRUCTOR", "ADMIN")
                    // V080 instructor-marked attendance. The student self-status GET is
                    // declared FIRST because Spring Security takes the first match, and the
                    // blanket instructor roll-call rule below would otherwise 403 the
                    // student's own read. The student has NO attendance write rule anywhere —
                    // attendance is marked by the instructor only.
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/attendance/my-status").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/attendance").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/assessments/*/attendance").hasAnyRole("INSTRUCTOR", "ADMIN")
                    // Cross-course roll-call. Read-only, instructor/admin only; the service
                    // narrows it to assessments the caller owns. Declared as defense in depth
                    // so a student can never read another student's attendance list.
                    .requestMatchers(HttpMethod.GET, "/api/attendance/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    // Live Monitoring's "Slot Booked Students" view and its course/level
                    // filter options. The service scopes rows to what the caller owns, but
                    // the role is declared here as defense in depth so a student can never
                    // reach the endpoint at all.
                    .requestMatchers(HttpMethod.GET, "/api/assessments/monitoring/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    // Scope-wide policy read/write (the course/level filter replaces the
                    // old per-assessment selector). Service-level ownership checks do the
                    // real work; the role here keeps a student out entirely.
                    .requestMatchers(HttpMethod.PUT, "/api/assessments/monitoring/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/sections/*/availability").hasRole("STUDENT")
                    // Per-section clock (V070). Declared BEFORE the sections/** rule below,
                    // which is INSTRUCTOR/ADMIN, because Spring Security takes the first
                    // match — without these the student's own clock would 403.
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/sections/*/time").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/sections/time").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.POST, "/api/assessments/*/sections/*/time/enter").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.POST, "/api/assessments/*/sections/*/time/heartbeat").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.POST, "/api/assessments/*/sections/*/time/leave").hasRole("STUDENT")
                    .requestMatchers("/api/assessments/*/sections/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    // Result CSV download is role-scoped inside the service (students get
                    // only their own result; instructors/ADMIN are owner-gated on all).
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/results/download").authenticated()
                    // Instructor/admin may cancel (POST .../cancel) or remove (DELETE) a
                    // student's booking. Both are owner-gated in BookingEngine; the
                    // /api/student/** self-service booking routes are untouched, so a
                    // student can still only ever manage their own booking.
                    .requestMatchers(HttpMethod.POST, "/api/assessments/*/bookings/*/cancel").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/assessments/*/bookings/*").hasAnyRole("INSTRUCTOR", "ADMIN")
                    // Staff-side booking create / reschedule / availability-for-a-student.
                    // The service re-asserts assessment ownership on each, so these matchers
                    // are defense in depth: a student role can never reach them even if a
                    // service check regressed. The /api/student/** self-service routes below
                    // are untouched — a student still only ever manages their own booking.
                    .requestMatchers(HttpMethod.POST, "/api/assessments/*/bookings").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/assessments/*/bookings/*").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/bookings/available-slots").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/assessments/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .requestMatchers(
                            HttpMethod.POST,
                            "/api/assessments/*/questions",
                            "/api/assessments/*/questions/upload-csv",
                            "/api/assessments/*/questions/upload-csv/preview",
                            "/api/assessments/*/questions/sections/*/upload-csv",
                            "/api/assessments/*/questions/sections/*/upload-csv/preview",
                            "/api/assessments/review/feedback"
                        ).hasAnyRole("INSTRUCTOR", "ADMIN")
                    // Section-scoped bulk-upload template + resolved question format
                    .requestMatchers(
                            HttpMethod.GET,
                            "/api/assessments/*/questions/sections/*/template-csv",
                            "/api/assessments/*/questions/sections/*/format",
                            "/api/assessments/questions/template-csv"
                        ).hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/assessments/*/book", "/api/assessments/run", "/api/assessments/submit", "/api/assessments/submit-async", "/api/assessments/*/finish", "/api/assessments/review/request", "/api/assessments/*/questions/*/mcq-answer", "/api/assessments/*/questions/*/script-answer", "/api/assessments/*/linux-progress/evaluate").hasRole("STUDENT")
                    // Venue-allocation booking system: /api/student/bookings (view + book) and
                    // /api/student/** generally are STUDENT-only via the /api/student/** matcher above.
                    // Execution architecture: student sees own jobs; instructor/admin sees all; pool status is instructor/admin only
                    .requestMatchers(HttpMethod.GET, "/api/assessments/pools/status").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/execution/system-status").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/execution/worker-health").hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/execution-status", "/api/assessments/*/execution-jobs", "/api/assessments/*/submissions/*/status").authenticated()
                    .requestMatchers(HttpMethod.POST, "/api/linux-env/*/start", "/api/linux-env/*/exec", "/api/linux-env/*/stop").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.GET, "/api/linux-env/*/status").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.POST, "/api/assessments/*/proctoring-policy/reset").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/proctoring-policy/state").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/unlock-status").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/my-questions", "/api/assessments/my-slots", "/api/assessments/*/result-status", "/api/assessments/*/linux-progress", "/api/assessments/*/section-progress", "/api/assessments/*/attempts").hasRole("STUDENT")
                    // The student's own graded result. The controller's resolveStudentId already
                    // forces the STUDENT role and the caller's own id; pinning the URL layer to
                    // STUDENT removes the only authenticated-but-not-student path into it (F-3).
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/result").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/categories/enabled", "/api/assessments/categories/*/types/enabled").hasAnyRole("INSTRUCTOR", "ADMIN")
                        // Code review and instructor feedback are instructor-owned academic
                    // operations (see PermissionService: ADMIN deliberately does NOT hold
                    // ASSESSMENT_REVIEW). The URL layer used to advertise ADMIN here and
                    // then the method-level @PreAuthorize rejected it with a bare 403, so
                    // the two layers disagreed about who the surface was for. Match the
                    // method security so the answer is consistent and self-explanatory.
                    .requestMatchers(HttpMethod.GET, "/api/assessments/review/submissions").hasRole("INSTRUCTOR")
                    .requestMatchers(HttpMethod.POST, "/api/assessments/review/feedback").hasRole("INSTRUCTOR")
                    .requestMatchers(HttpMethod.GET, "/api/courses/mine", "/api/assessments/mine", "/api/assessments/*/results", "/api/assessments/*/report", "/api/assessments/*/linux-marked-sheet").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/modules/*/quizzes/*/attempts").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(
                            "/api/proctoring/sessions/start",
                            "/api/proctoring/sessions/my-active",
                            "/api/proctoring/sessions/*/status",
                            "/api/proctoring/sessions/*/start-exam",
                            "/api/proctoring/sessions/*/register-face",
                            "/api/proctoring/sessions/*/media-status",
                            "/api/proctoring/sessions/*/end",
                            "/api/proctoring/sessions/*/heartbeat",
                                "/api/proctoring/sessions/*/analyze-frame",
                                "/api/proctoring/sessions/*/analyze-audio",
                                "/api/proctoring/violations/report"
                    ).hasRole("STUDENT")
                    // Live proctoring / live monitoring are NOT an Admin responsibility.
                    // These are per-assessment operational surfaces owned by the instructor
                    // who owns the assessment, so they are INSTRUCTOR-only. Admin keeps
                    // platform administration and administrative reports (including the
                    // proctoring details embedded in a historical result report, which is
                    // served by the report endpoints and never passes through here).
                    .requestMatchers(
                                     "/api/proctoring/sessions/*/latest-frame",
                                     "/api/proctoring/sessions/*/logs")
                        .hasRole("INSTRUCTOR")
                    // Infrastructure health is not a supervision surface, so it stays
                    // readable by non-instructor operators.
                    .requestMatchers("/api/proctoring/integration/health")
                        .hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers("/api/proctoring/sessions/monitor",
                                     "/api/proctoring/sessions/*/reject",
                                     "/api/proctoring/sessions/*/warn",
                                     "/api/proctoring/sessions/*/terminate",
                                     "/api/proctoring/sessions/*/flag",
                                     "/api/proctoring/sessions/*/mark-invalid",
                                     "/api/proctoring/sessions/*/override",
                                     "/api/proctoring/assessments/*/logs",
                                     "/api/proctoring/assessments/*/summary")
                        .hasRole("INSTRUCTOR")
                    .requestMatchers("/api/admin/**").hasRole("ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/instructor/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/instructor/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/instructor/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PATCH, "/api/instructor/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/instructor/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/code-reviews").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.GET, "/api/code-reviews/student").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.GET, "/api/code-reviews/instructor").hasAnyRole("INSTRUCTOR", "ADMIN")
                    // Code-review write verbs are instructor/admin only at the URL layer too;
                    // the service re-checks the per-item participation predicate (INS-01).
                    .requestMatchers(HttpMethod.POST, "/api/code-reviews/solution",
                            "/api/code-reviews/*/solution", "/api/code-reviews/*/messages").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PATCH, "/api/code-reviews/*/status").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers("/api/code-reviews/**").authenticated()
                    .requestMatchers("/api/profile/**").authenticated()
                    .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                    .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // ── Hidden-answer data (assessment test cases) is instructor-only ──
                        // Student-accessible quiz GETs (QuizService sanitizes questions and strips correctOption for students)
                        .requestMatchers(HttpMethod.GET,
                            "/api/modules/*/quizzes/random",
                            "/api/modules/*/quizzes/start",
                            "/api/modules/*/quizzes/attempts",
                            "/api/modules/*/quizzes/pass-status").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET,
                            "/api/modules/*/quizzes",
                            "/api/modules/*/quizzes/*").hasAnyRole("STUDENT", "INSTRUCTOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET,
                            "/api/assessments/*/questions").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/courses/**", "/api/modules/**").authenticated()
.requestMatchers(HttpMethod.GET, "/api/code/languages").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/assessments").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/available").authenticated()
                        .anyRequest().authenticated()
                )
                .headers(headers -> headers
                    .addHeaderWriter(
                        new XFrameOptionsHeaderWriter(XFrameOptionsHeaderWriter.XFrameOptionsMode.SAMEORIGIN))
                    .addHeaderWriter(
                        (request, response) -> response.setHeader("X-Content-Type-Options", "nosniff")))
                 .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                 .addFilterAfter(uploadAccessFilter, JwtAuthenticationFilter.class)
                 .addFilterBefore(aiIngestFilter, JwtAuthenticationFilter.class)
                 .addFilterBefore(requestLoggingFilter, AiIngestFilter.class)
                 // Outermost of the custom filters: it must bound the proctoring body
                 // BEFORE AiIngestFilter reads it (that filter buffers the raw body to
                 // verify the HMAC), otherwise the cap would be applied after the damage.
                 .addFilterBefore(proctoringBodySizeFilter, RequestLoggingFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.stream(corsAllowedOrigins.split(","))
            .map(s -> s.trim())
            .filter(origin -> !origin.isBlank())
            .collect(Collectors.toList());
        configuration.setAllowedOriginPatterns(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
