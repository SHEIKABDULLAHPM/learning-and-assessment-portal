package com.miniprojects.learnandassessportal.config;

import com.miniprojects.learnandassessportal.security.UrlEncryptionService;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/**
 * Transparently converts incoming URL path variables and query parameters to Long assessment IDs.
 *
 * <p>Accepts either:
 * <ul>
 *   <li>An authenticated, encrypted URL token (AES-256-GCM) which is decrypted and verified.</li>
 *   <li>A numeric integer string (for backward compatibility during migration and tests).</li>
 * </ul>
 */
@Component
public class StringToAssessmentIdConverter implements Converter<String, Long> {

    private final UrlEncryptionService urlEncryptionService;

    public StringToAssessmentIdConverter(UrlEncryptionService urlEncryptionService) {
        this.urlEncryptionService = urlEncryptionService;
    }

    @Override
    public Long convert(String source) {
        if (source == null || source.isBlank()) {
            return null;
        }
        String trimmed = source.trim();
        // Backward compatibility: If purely numeric, parse directly as Long
        if (trimmed.matches("^[0-9]+$")) {
            return Long.parseLong(trimmed);
        }
        // Encrypted URL token: decrypt and authenticate (handles assessment: and quiz: tokens)
        return UrlEncryptionService.decryptAssessmentOrQuizStatic(trimmed);
    }
}

