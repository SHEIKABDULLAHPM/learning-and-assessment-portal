package com.miniprojects.learnandassessportal.security;

import com.miniprojects.learnandassessportal.config.StringToAssessmentIdConverter;
import com.miniprojects.learnandassessportal.config.StringToCourseIdConverter;
import com.miniprojects.learnandassessportal.exception.InvalidEncryptedTokenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class UrlEncryptionServiceTest {

    private static final String HIGH_ENTROPY_KEY = "test-master-secret-key-32bytes-long-123456";
    private UrlEncryptionService encryptionService;

    @BeforeEach
    void setUp() {
        encryptionService = new UrlEncryptionService(HIGH_ENTROPY_KEY, 1);
    }

    @Test
    @DisplayName("Encrypt and decrypt course ID produces identical value")
    void testCourseIdRoundTrip() {
        Integer originalCourseId = 101;
        String token = encryptionService.encryptCourseId(originalCourseId);

        assertNotNull(token);
        assertTrue(token.length() > 50, "Encrypted token must be an opaque base64url token");
        assertFalse(token.contains("/"), "Token must be URL-safe");
        assertFalse(token.contains("+"), "Token must be URL-safe");
        assertFalse(token.contains("="), "Token must be unpadded");

        Integer decryptedCourseId = encryptionService.decryptCourseId(token);
        assertEquals(originalCourseId, decryptedCourseId);
    }

    @Test
    @DisplayName("Encrypt and decrypt assessment ID produces identical value")
    void testAssessmentIdRoundTrip() {
        Long originalAssessmentId = 6098L;
        String token = encryptionService.encryptAssessmentId(originalAssessmentId);

        assertNotNull(token);
        assertTrue(token.length() > 50);

        Long decryptedAssessmentId = encryptionService.decryptAssessmentId(token);
        assertEquals(originalAssessmentId, decryptedAssessmentId);
    }

    @Test
    @DisplayName("Nonce uniqueness: encrypting the same ID 100 times produces 100 unique tokens")
    void testNonceUniqueness() {
        Long assessmentId = 555L;
        Set<String> generatedTokens = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            String token = encryptionService.encryptAssessmentId(assessmentId);
            assertTrue(generatedTokens.add(token), "Token was duplicated! Nonce or salt must be unique per operation");
            assertEquals(assessmentId, encryptionService.decryptAssessmentId(token));
        }
        assertEquals(100, generatedTokens.size());
    }

    @Test
    @DisplayName("Tampered ciphertext is rejected by authenticated encryption (AES-GCM tag mismatch)")
    void testTamperedCiphertextRejected() {
        String token = encryptionService.encryptCourseId(20);
        byte[] raw = Base64.getUrlDecoder().decode(token);

        // Tamper with a ciphertext byte (after version, salt, nonce: index 30)
        raw[30] ^= 0x55;
        String tamperedToken = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

        InvalidEncryptedTokenException ex = assertThrows(InvalidEncryptedTokenException.class, () ->
                encryptionService.decryptCourseId(tamperedToken));
        assertTrue(ex.getMessage().contains("verification failed") || ex.getMessage().contains("tampered"),
                "Tampered ciphertext must cause verification failure");
    }

    @Test
    @DisplayName("Tampered authentication tag is rejected")
    void testTamperedTagRejected() {
        String token = encryptionService.encryptAssessmentId(1234L);
        byte[] raw = Base64.getUrlDecoder().decode(token);

        // Tamper with the last byte (authentication tag)
        raw[raw.length - 1] ^= 0x01;
        String tamperedToken = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

        assertThrows(InvalidEncryptedTokenException.class, () ->
                encryptionService.decryptAssessmentId(tamperedToken));
    }

    @Test
    @DisplayName("Tampered nonce is rejected")
    void testTamperedNonceRejected() {
        String token = encryptionService.encryptAssessmentId(1234L);
        byte[] raw = Base64.getUrlDecoder().decode(token);

        // Nonce is bytes 17..28
        raw[18] ^= 0x01;
        String tamperedToken = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

        assertThrows(InvalidEncryptedTokenException.class, () ->
                encryptionService.decryptAssessmentId(tamperedToken));
    }

    @Test
    @DisplayName("Tampered salt is rejected")
    void testTamperedSaltRejected() {
        String token = encryptionService.encryptAssessmentId(1234L);
        byte[] raw = Base64.getUrlDecoder().decode(token);

        // Salt is bytes 1..16
        raw[5] ^= 0x01;
        String tamperedToken = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

        assertThrows(InvalidEncryptedTokenException.class, () ->
                encryptionService.decryptAssessmentId(tamperedToken));
    }

    @Test
    @DisplayName("Unsupported format version byte is rejected")
    void testUnsupportedVersionRejected() {
        String token = encryptionService.encryptCourseId(20);
        byte[] raw = Base64.getUrlDecoder().decode(token);

        // Version is byte 0
        raw[0] = 0x02; // Change version 1 to 2
        String invalidVersionToken = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);

        InvalidEncryptedTokenException ex = assertThrows(InvalidEncryptedTokenException.class, () ->
                encryptionService.decryptCourseId(invalidVersionToken));
        assertTrue(ex.getMessage().contains("Unsupported identifier token version"));
    }

    @Test
    @DisplayName("Malformed Base64 is rejected")
    void testMalformedBase64Rejected() {
        assertThrows(InvalidEncryptedTokenException.class, () ->
                encryptionService.decryptCourseId("!!!not-valid-base64-url???"));
    }

    @Test
    @DisplayName("Truncated token is rejected")
    void testTruncatedTokenRejected() {
        assertThrows(InvalidEncryptedTokenException.class, () ->
                encryptionService.decryptCourseId("AQECAwQFBgc="));
    }

    @Test
    @DisplayName("Cross-resource confusion prevented: course token cannot be decrypted as assessment token")
    void testCrossResourceTokenRejected() {
        String courseToken = encryptionService.encryptCourseId(101);

        InvalidEncryptedTokenException ex = assertThrows(InvalidEncryptedTokenException.class, () ->
                encryptionService.decryptAssessmentId(courseToken));
        assertTrue(ex.getMessage().contains("resource type mismatch"));
    }

    @Test
    @DisplayName("Cross-resource confusion prevented: assessment token cannot be decrypted as course token")
    void testAssessmentTokenCannotBeDecryptedAsCourse() {
        String assessmentToken = encryptionService.encryptAssessmentId(6098L);

        InvalidEncryptedTokenException ex = assertThrows(InvalidEncryptedTokenException.class, () ->
                encryptionService.decryptCourseId(assessmentToken));
        assertTrue(ex.getMessage().contains("resource type mismatch"));
    }

    @Test
    @DisplayName("Token decrypted with wrong master key fails authentication safely")
    void testWrongMasterKeyFails() {
        String token = encryptionService.encryptCourseId(101);
        UrlEncryptionService otherService = new UrlEncryptionService("different-secret-key-that-is-at-least-32-chars!", 1);

        assertThrows(InvalidEncryptedTokenException.class, () ->
                otherService.decryptCourseId(token));
    }

    @Test
    @DisplayName("Null and blank handling")
    void testNullBlankHandling() {
        assertNull(encryptionService.encryptCourseId(null));
        assertNull(encryptionService.encryptAssessmentId(null));
        assertNull(encryptionService.decryptCourseId(null));
        assertNull(encryptionService.decryptCourseId("   "));
        assertNull(encryptionService.decryptAssessmentId(null));
        assertNull(encryptionService.decryptAssessmentId("   "));
    }

    @Test
    @DisplayName("StringToAssessmentIdConverter handles both encrypted tokens and numeric IDs")
    void testStringToAssessmentIdConverter() {
        StringToAssessmentIdConverter converter = new StringToAssessmentIdConverter(encryptionService);

        // Numeric string (backward compatibility)
        assertEquals(42L, converter.convert("42"));
        assertEquals(999001L, converter.convert(" 999001 "));

        // Encrypted token
        String token = encryptionService.encryptAssessmentId(999001L);
        assertEquals(999001L, converter.convert(token));

        // Tampered token
        assertThrows(InvalidEncryptedTokenException.class, () -> converter.convert(token + "xyz"));

        // Course token must be rejected by assessment converter (BUG-3 cross-resource check)
        String courseToken = encryptionService.encryptCourseId(101);
        assertThrows(InvalidEncryptedTokenException.class, () -> converter.convert(courseToken));
        assertThrows(InvalidEncryptedTokenException.class,
                () -> UrlEncryptionService.decryptAssessmentOrQuizStatic(courseToken));
    }

    @Test
    @DisplayName("StringToCourseIdConverter handles both encrypted tokens and numeric IDs")
    void testStringToCourseIdConverter() {
        StringToCourseIdConverter converter = new StringToCourseIdConverter(encryptionService);

        // Numeric string (backward compatibility)
        assertEquals(20, converter.convert("20"));
        assertEquals(101, converter.convert(" 101 "));

        // Encrypted token
        String token = encryptionService.encryptCourseId(101);
        assertEquals(101, converter.convert(token));

        // Tampered token
        assertThrows(InvalidEncryptedTokenException.class, () -> converter.convert(token + "xyz"));

        // Assessment token must be rejected by course converter
        String assessmentToken = encryptionService.encryptAssessmentId(999L);
        assertThrows(InvalidEncryptedTokenException.class, () -> converter.convert(assessmentToken));
    }
}

