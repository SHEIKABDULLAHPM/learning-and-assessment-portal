package com.miniprojects.learnandassessportal.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Base64;

@Component
public class EvidenceEncryptionKeyProvider {

    private static final String DEFAULT_BASE64_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static volatile byte[] keyBytes = Base64.getDecoder().decode(DEFAULT_BASE64_KEY);

    EvidenceEncryptionKeyProvider(@Value("${security.evidence.encryption-key:}") String base64Key) {
        String resolvedKey = (base64Key == null || base64Key.isBlank()) ? DEFAULT_BASE64_KEY : base64Key;
        byte[] decoded = Base64.getDecoder().decode(resolvedKey);
        if (decoded.length < 32) {
            throw new IllegalStateException("Evidence encryption key must be at least 32 bytes");
        }
        keyBytes = Arrays.copyOf(decoded, decoded.length);
    }

    public static byte[] getKeyBytes() {
        return Arrays.copyOf(keyBytes, keyBytes.length);
    }
}
