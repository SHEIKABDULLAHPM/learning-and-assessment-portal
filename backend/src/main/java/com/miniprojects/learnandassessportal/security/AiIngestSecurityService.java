package com.miniprojects.learnandassessportal.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class AiIngestSecurityService {

    private static final Logger log = LoggerFactory.getLogger(AiIngestSecurityService.class);

    private final String hmacKey;
    private final long maxSkewSeconds;
    private final long replayTtlSeconds;

    private final Map<String, Long> seenNonces = new ConcurrentHashMap<>();

    public AiIngestSecurityService(
            @Value("${proctoring.ai-callback-secret:}") String hmacKey,
            @Value("${proctoring.ingest.max-skew-seconds:300}") long maxSkewSeconds,
            @Value("${proctoring.ingest.replay-ttl-seconds:900}") long replayTtlSeconds) {
        if (hmacKey == null || hmacKey.isBlank() || isPlaceholder(hmacKey)) {
            throw new IllegalStateException(
                    "AI ingest HMAC key (proctoring.ai-callback-secret) must be configured with a strong, "
                            + "deployment-specific secret (the default placeholder is not allowed).");
        }
        this.hmacKey = hmacKey;
        this.maxSkewSeconds = maxSkewSeconds;
        this.replayTtlSeconds = replayTtlSeconds;
    }

    public void validateOrThrow(String rawBody, String signatureHeader, String nonceHeader, String timestampHeader) {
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
            log.warn("AI ingest request rejected: timestamp expired (skew {}s, limit {}s)", Math.abs(now - timestamp), maxSkewSeconds);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "AI ingest timestamp expired");
        }

        String nonceKey = nonceHeader + ":" + timestamp;
        if (seenNonces.putIfAbsent(nonceKey, now) != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "AI ingest replay detected");
        }

        String payload = timestampHeader + "." + nonceHeader + "." + rawBody;
        String expected = hmacSha256(payload, hmacKey);
        if (!constantTimeEquals(expected, signatureHeader)) {
            // Deliberately no body / expected-signature detail: the raw payload can
            // contain proctoring evidence frames, and the expected HMAC is secret.
            log.warn("AI ingest request rejected: signature mismatch (ts={}, nonce={})", timestamp, nonceHeader);
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid AI ingest signature");
        }
    }

    @Scheduled(fixedDelay = 60000)
    public void cleanupOldNonces() {
        long cutoff = Instant.now().getEpochSecond() - replayTtlSeconds;
        seenNonces.values().removeIf(v -> v < cutoff);
    }

    private boolean isPlaceholder(String value) {
        String lower = value.toLowerCase();
        return lower.contains("change-me")
                || lower.contains("replace-with")
                || lower.contains("placeholder")
                || lower.contains("secret-key");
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