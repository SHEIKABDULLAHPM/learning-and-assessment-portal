package com.miniprojects.learnandassessportal.utils;

import com.miniprojects.learnandassessportal.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtUtils {

    private final SecretKey jwtSecretKey;
    private final long accessTokenExpiryMs;
    private final String issuer;
    private final String audience;

    public JwtUtils(
            @Value("${jwt.secret:}") String jwtSecret,
            @Value("${jwt.access-minutes:15}") long accessMinutes,
            @Value("${jwt.issuer:lap-auth}") String issuer,
            @Value("${jwt.audience:lap-clients}") String audience) {
        if (jwtSecret == null || jwtSecret.isBlank() || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "JWT secret must be configured via jwt.secret and be at least 32 bytes long");
        }
        if (jwtSecret.contains("change-me") || jwtSecret.contains("dev-only") || jwtSecret.contains("please-override")) {
            throw new IllegalStateException("The default/placeholder JWT secret must not be used");
        }
        this.jwtSecretKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenExpiryMs = accessMinutes * 60_000L;
        this.issuer = issuer;
        this.audience = audience;
    }

    public String generateAccessToken(User user) {
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
            .audience().add(audience).and()
                .subject(user.getEmail())
                .claim("role", user.getRole().toString())
                .claim("userId", user.getUserId())
                .claim("fullName", user.getFullName())
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + accessTokenExpiryMs))
                .signWith(jwtSecretKey)
                .compact();
    }

    public String getEmailFromToken(String token) {
        Claims claims = parseClaims(token);
        return claims.getSubject();
    }

    public String getRoleFromToken(String token) {
        Claims claims = parseClaims(token);
        return (String) claims.get("role");
    }

    public String getFullNameFromToken(String token) {
        Claims claims = parseClaims(token);
        return (String) claims.get("fullName");
    }

    public Integer getUserIdFromToken(String token) {
        Claims claims = parseClaims(token);
        Object userIdClaim = claims.get("userId");
        if (userIdClaim instanceof Integer integer) {
            return integer;
        }
        if (userIdClaim instanceof Number number) {
            return number.intValue();
        }
        return null;
    }

    public boolean validateToken(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private Claims parseClaims(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(jwtSecretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        if (claims.getIssuer() == null || !claims.getIssuer().equals(issuer)) {
            throw new IllegalArgumentException("Invalid token issuer");
        }
        if (claims.getAudience() == null || !claims.getAudience().contains(audience)) {
            throw new IllegalArgumentException("Invalid token audience");
        }
        Date expiration = claims.getExpiration();
        if (expiration == null || expiration.before(new Date())) {
            throw new IllegalArgumentException("Token expired");
        }
        return claims;
    }
}
