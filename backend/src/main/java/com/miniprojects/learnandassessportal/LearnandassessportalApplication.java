package com.miniprojects.learnandassessportal;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.retry.annotation.EnableRetry;

// UserDetailsServiceAutoConfiguration is excluded on purpose: authentication is
// JWT-only (JwtAuthenticationFilter + DB-backed AuthService), so the auto-config's
// generated in-memory user + its "generated security password" startup warning
// would be dead weight implying an account that cannot actually log in.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableScheduling
@EnableAsync
@EnableRetry
public class LearnandassessportalApplication {

	public static void main(String[] args) {
		SpringApplication.run(LearnandassessportalApplication.class, args);
	}

}
