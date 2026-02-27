package com.miniprojects.learnandassessportal.controller;

import com.miniprojects.learnandassessportal.dto.*;
import com.miniprojects.learnandassessportal.model.User;
import com.miniprojects.learnandassessportal.service.AuthService;
import com.miniprojects.learnandassessportal.utils.JwtUtils;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired private AuthService authService;
    @Autowired private JwtUtils jwtUtils;

    /** Utility: create an HttpOnly, SameSite=Lax cookie holding the JWT */
    private Cookie buildJwtCookie(String token) {
        Cookie cookie = new Cookie("jwt", token);
        cookie.setHttpOnly(true);
        cookie.setSecure(false);          // set true in production (HTTPS)
        cookie.setPath("/");
        cookie.setMaxAge(24 * 60 * 60);   // 24 h – matches token expiry
        cookie.setAttribute("SameSite", "Lax");
        return cookie;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody RegisterRequest request,
                                                  HttpServletResponse httpResponse) {
        User user = authService.register(request);
        String token = authService.generateTokenForUser(user);
        httpResponse.addCookie(buildJwtCookie(token));

        AuthResponse response = new AuthResponse("User registered successfully", user.getRole().name(), null);
        response.setUserId(user.getUserId());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest request,
                                               HttpServletResponse httpResponse) {
        User user = authService.login(request);
        String token = authService.generateTokenForUser(user);
        httpResponse.addCookie(buildJwtCookie(token));

        AuthResponse response = new AuthResponse("Login Successful", user.getRole().name(), null);
        response.setUserId(user.getUserId());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/google")
    public ResponseEntity<AuthResponse> googleLogin(@RequestBody GoogleLoginRequest request,
                                                     HttpServletResponse httpResponse) {
        AuthResponse authResponse = authService.googleLogin(request);
        // The token was set inside authResponse; move it to a cookie instead
        if (authResponse.getToken() != null) {
            httpResponse.addCookie(buildJwtCookie(authResponse.getToken()));
            authResponse.setToken(null);   // don't leak the token in the body
        }
        return ResponseEntity.ok(authResponse);
    }

    /** Returns the current authenticated user's info based on the JWT cookie */
    @GetMapping("/me")
    public ResponseEntity<?> me(HttpServletRequest request) {
        String token = extractTokenFromCookies(request);
        if (token == null || !jwtUtils.validateToken(token)) {
            return ResponseEntity.status(401).body(Map.of("message", "Not authenticated"));
        }
        String email  = jwtUtils.getEmailFromToken(token);
        String role   = jwtUtils.getRoleFromToken(token);
        Integer userId = jwtUtils.  getUserIdFromToken(token);
        return ResponseEntity.ok(Map.of("email", email, "role", role, "userId", userId));
    }

    /** Clears the JWT cookie */
    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletResponse httpResponse) {
        Cookie cookie = new Cookie("jwt", "");
        cookie.setHttpOnly(true);
        cookie.setSecure(false);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        cookie.setAttribute("SameSite", "Lax");
        httpResponse.addCookie(cookie);
        return ResponseEntity.ok(Map.of("message", "Logged out"));
    }

    private String extractTokenFromCookies(HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        for (Cookie c : request.getCookies()) {
            if ("jwt".equals(c.getName())) return c.getValue();
        }
        return null;
    }
}
