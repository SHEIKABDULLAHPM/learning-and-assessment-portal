package com.miniprojects.learnandassessportal.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Base64;

@Component
public class EvidenceEncryptionKeyProvider {

    /** Public shipped default; MUST never be accepted. */
    private static final String SHIPPED_DEFAULT_BASE64_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static volatile byte[] keyBytes;

    EvidenceEncryptionKeyProvider(@Value("${security.evidence.encryption-key:}") String base64Key) {
        if (base64Key == null || base64Key.isBlank()) {
            throw new IllegalStateException(
                    "Evidence encryption key is not configured. Set security.evidence.encryption-key "
                            + "(a base64 >32-byte secret) before starting the application.");
        }
        if (SHIPPED_DEFAULT_BASE64_KEY.equals(base64Key) || base64Key.contains("change-me")) {
            throw new IllegalStateException(
                    "The default/placeholder evidence encryption key must not be used "
                            + "(set a strong random security.evidence.encryption-key)");
        }
        byte[] decoded = Base64.getDecoder().decode(base64Key);
        if (decoded.length < 32) {
            throw new IllegalStateException("Evidence encryption key must be at least 32 bytes");
        }
        keyBytes = Arrays.copyOf(decoded, decoded.length);
    }

    public static byte[] getKeyBytes() {
        if (keyBytes == null) {
            throw new IllegalStateException(
                    "Evidence encryption key has not been initialized; the application failed to start safely.");
        }
        return Arrays.copyOf(keyBytes, keyBytes.length);
    }
}
