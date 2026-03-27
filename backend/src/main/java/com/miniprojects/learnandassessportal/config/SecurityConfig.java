<<<<<<< Updated upstream
package com.miniprojects.learnandassessportal.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @org.springframework.beans.factory.annotation.Value("${cors.allowed-origins:http://localhost:*,http://127.0.0.1:*}")
    private String corsAllowedOrigins;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .authorizeHttpRequests(auth -> auth
                    .requestMatchers("/api/auth/**", "/error").permitAll()
                    .requestMatchers("/ws/**").permitAll()
                    .requestMatchers("/api/proctoring/violations/report").permitAll()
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
                    .requestMatchers(HttpMethod.POST, "/api/practice-problems/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/practice-problems/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/practice-problems/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/assessments", "/api/assessments/ensure-for-course/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/assessments/*/settings", "/api/assessments/questions/**", "/api/assessments/slots/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/assessments/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .requestMatchers(
                            HttpMethod.POST,
                            "/api/assessments/*/questions",
                            "/api/assessments/*/questions/upload-csv",
                            "/api/assessments/review/feedback"
                        ).hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/assessments/*/book", "/api/assessments/run", "/api/assessments/submit", "/api/assessments/*/finish", "/api/assessments/review/request").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/my-questions", "/api/assessments/my-slots", "/api/assessments/my-results").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/courses/mine", "/api/assessments/mine", "/api/assessments/review/submissions", "/api/assessments/*/results").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/assessments/*/slots").hasAnyRole("INSTRUCTOR", "ADMIN")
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
                                "/api/proctoring/sessions/*/analyze-audio"
                    ).hasRole("STUDENT")
                    .requestMatchers("/api/proctoring/sessions/pending",
                                     "/api/proctoring/sessions/monitor",
                                     "/api/proctoring/sessions/*/approve",
                                     "/api/proctoring/sessions/*/reject",
                                     "/api/proctoring/sessions/*/warn",
                                     "/api/proctoring/sessions/*/terminate",
                                     "/api/proctoring/sessions/*/flag",
                                     "/api/proctoring/sessions/*/mark-invalid",
                                     "/api/proctoring/assessments/*/logs",
                                     "/api/proctoring/assessments/*/summary")
                        .hasAnyRole("FACULTY", "INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/courses/**", "/api/modules/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/code/languages").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/assessments/available").permitAll()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.stream(corsAllowedOrigins.split(","))
            .map(String::trim)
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
=======
package com.miniprojects.learnandassessportal.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @org.springframework.beans.factory.annotation.Value("${cors.allowed-origins:http://localhost:*,http://127.0.0.1:*}")
    private String corsAllowedOrigins;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .authorizeHttpRequests(auth -> auth
                    .requestMatchers("/api/auth/**", "/error").permitAll()
                    .requestMatchers("/ws/**").permitAll()
                    .requestMatchers("/api/proctoring/violations/report").permitAll()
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
                    .requestMatchers(HttpMethod.POST, "/api/practice-problems/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/practice-problems/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/practice-problems/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/assessments", "/api/assessments/ensure-for-course/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/assessments/*/settings", "/api/assessments/questions/**", "/api/assessments/slots/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.DELETE, "/api/assessments/**").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .requestMatchers(
                            HttpMethod.POST,
                            "/api/assessments/*/questions",
                            "/api/assessments/*/questions/upload-csv",
                            "/api/assessments/review/feedback"
                        ).hasAnyRole("INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/assessments/*/book", "/api/assessments/run", "/api/assessments/submit", "/api/assessments/*/finish", "/api/assessments/review/request").hasRole("STUDENT")
                    .requestMatchers(HttpMethod.GET, "/api/assessments/*/my-questions", "/api/assessments/my-slots", "/api/assessments/my-results").hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/courses/mine", "/api/assessments/mine", "/api/assessments/review/submissions", "/api/assessments/*/results").hasAnyRole("INSTRUCTOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/assessments/*/slots").hasAnyRole("INSTRUCTOR", "ADMIN")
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
                                "/api/proctoring/sessions/*/analyze-audio"
                    ).hasRole("STUDENT")
                    .requestMatchers("/api/proctoring/sessions/pending",
                                     "/api/proctoring/sessions/monitor",
                                     "/api/proctoring/sessions/*/approve",
                                     "/api/proctoring/sessions/*/reject",
                                     "/api/proctoring/sessions/*/warn",
                                     "/api/proctoring/sessions/*/terminate",
                                     "/api/proctoring/sessions/*/flag",
                                     "/api/proctoring/sessions/*/mark-invalid",
                                     "/api/proctoring/assessments/*/logs",
                                     "/api/proctoring/assessments/*/summary")
                        .hasAnyRole("FACULTY", "INSTRUCTOR", "ADMIN")
                    .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/courses/**", "/api/modules/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/code/languages").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/assessments/available").permitAll()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.stream(corsAllowedOrigins.split(","))
            .map(String::trim)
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
>>>>>>> Stashed changes
