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

    /**
     * The secret value shipped as a default in application.properties /
     * docker-compose.yml. It is public knowledge and MUST never be accepted, even
     * if it meets the length check.
     */
    private static final String SHIPPED_DEFAULT_SECRET =
            "a1b2c3d4e5f6g7h8i9j0k1l2m3n4o5p6q7r8s9t0u1v2w3x4y5z6a7b8c9d0e1f2";

    /** Minimum number of distinct characters required to reject trivially weak secrets. */
    private static final int MIN_DISTINCT_CHARS = 8;

    public JwtUtils(
            @Value("${jwt.secret:}") String jwtSecret,
            @Value("${jwt.access-minutes:15}") long accessMinutes,
            @Value("${jwt.issuer:lap-auth}") String issuer,
            @Value("${jwt.audience:lap-clients}") String audience) {
        if (jwtSecret == null || jwtSecret.isBlank() || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "JWT secret must be configured via jwt.secret and be at least 32 bytes long");
        }
        if (SHIPPED_DEFAULT_SECRET.equals(jwtSecret)
                || jwtSecret.contains("change-me") || jwtSecret.contains("dev-only")
                || jwtSecret.contains("please-override")) {
            throw new IllegalStateException("The default/placeholder JWT secret must not be used");
        }
        long distinctChars = jwtSecret.chars().distinct().count();
        if (distinctChars < MIN_DISTINCT_CHARS) {
            throw new IllegalStateException(
                    "JWT secret is too weak: expected at least " + MIN_DISTINCT_CHARS
                            + " distinct characters (found " + distinctChars + ")");
        }
        this.jwtSecretKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenExpiryMs = accessMinutes * 60_000L;
        this.issuer = issuer;
        this.audience = audience;
    }

    public String generateAccessToken(User user) {
        return generateAccessToken(user, null);
    }

    public String generateAccessToken(User user, Long sessionEpoch) {
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
            .audience().add(audience).and()
                .subject(user.getEmail())
                .claim("role", user.getRole().toString())
                .claim("userId", user.getUserId())
                .claim("fullName", user.getFullName())
                .claim("sessEpoch", sessionEpoch)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + accessTokenExpiryMs))
                .signWith(jwtSecretKey)
                .compact();
    }

    public Long getSessionEpochFromToken(String token) {
        Claims claims = parseClaims(token);
        Object epoch = claims.get("sessEpoch");
        if (epoch instanceof Number number) {
            return number.longValue();
        }
        return null;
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
