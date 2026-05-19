package com.miniprojects.learnandassessportal.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AiIngestSecurityService {

    private final String apiKey;
    private final String hmacKey;
    private final long maxSkewSeconds;
    private final long replayTtlSeconds;

    private final Map<String, Long> seenNonces = new ConcurrentHashMap<>();

    public AiIngestSecurityService(
            @Value("${proctoring.ingest.api-key:}") String apiKey,
            @Value("${proctoring.ingest.hmac-key:}") String hmacKey,
            @Value("${proctoring.ingest.max-skew-seconds:300}") long maxSkewSeconds,
            @Value("${proctoring.ingest.replay-ttl-seconds:900}") long replayTtlSeconds) {
        this.apiKey = apiKey;
        this.hmacKey = hmacKey;
        this.maxSkewSeconds = maxSkewSeconds;
        this.replayTtlSeconds = replayTtlSeconds;
    }

    public void validateOrThrow(String rawBody, String apiKeyHeader, String signatureHeader, String nonceHeader,
            String timestampHeader) {
        if (apiKeyHeader != null && !apiKeyHeader.isBlank() && apiKeyHeader.equals(apiKey)) {
            return;
        }
        if (hmacKey == null || hmacKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "AI ingest not configured");
        }
        if (signatureHeader == null || nonceHeader == null || timestampHeader == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Missing AI ingest signature headers");
        }

        long timestamp;
        try {
            timestamp = Long.parseLong(timestampHeader);
        } catch (NumberFormatException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid AI ingest timestamp");
        }

        long now = Instant.now().getEpochSecond();
        if (Math.abs(now - timestamp) > maxSkewSeconds) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "AI ingest timestamp expired");
        }

        String nonceKey = nonceHeader + ":" + timestamp;
        if (seenNonces.putIfAbsent(nonceKey, now) != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "AI ingest replay detected");
        }
        cleanupOldNonces(now);

        String payload = timestampHeader + "." + nonceHeader + "." + rawBody;
        String expected = hmacSha256(payload, hmacKey);
        if (!constantTimeEquals(expected, signatureHeader)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid AI ingest signature");
        }
    }

    private void cleanupOldNonces(long nowEpochSec) {
        for (Map.Entry<String, Long> entry : seenNonces.entrySet()) {
            if (nowEpochSec - entry.getValue() > replayTtlSeconds) {
                seenNonces.remove(entry.getKey());
            }
        }
    }

    private String hmacSha256(String data, String key) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Unable to validate AI ingest signature");
        }
    }

    private boolean constantTimeEquals(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        byte[] a = expected.getBytes(StandardCharsets.UTF_8);
        byte[] b = actual.getBytes(StandardCharsets.UTF_8);
        if (a.length != b.length) {
            return false;
        }
        int result = 0;
        for (int i = 0; i < a.length; i++) {
            result |= a[i] ^ b[i];
        }
        return result == 0;
    }
}
