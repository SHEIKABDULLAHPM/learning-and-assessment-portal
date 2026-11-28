package com.miniprojects.learnandassessportal.security;

import com.miniprojects.learnandassessportal.exception.InvalidEncryptedTokenException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * Enterprise-grade, OpenSSL-compatible, authenticated URL identifier encryption service.
 *
 * <p>Replaces sequential numerical database IDs (courseId, assessmentId) in URLs and public
 * APIs with opaque, tamper-evident, authenticated tokens.
 *
 * <h3>Cryptographic Architecture:</h3>
 * <ul>
 *   <li><b>Algorithm:</b> AES-256-GCM (Authenticated Encryption with Associated Data).</li>
 *   <li><b>Key Derivation:</b> HKDF-SHA-256 (RFC 5869) deriving a unique 256-bit AES key per token
 *       using a cryptographically secure 16-byte random salt and the application master secret.</li>
 *   <li><b>Nonce / IV:</b> Unique, cryptographically secure 12-byte (96-bit) nonce per encryption.
 *       Never reused across cipher operations.</li>
 *   <li><b>Authentication Tag:</b> 128-bit (16-byte) GCM authentication tag verified in constant time
 *       before accepting any decrypted data. Tampering causes immediate decryption failure.</li>
 *   <li><b>Encoding:</b> RFC 4648 URL-safe Base64 without padding (safe for URL path segments and query params).</li>
 *   <li><b>Versioning & Key Rotation:</b> Binary format starts with a 1-byte version identifier (0x01).</li>
 *   <li><b>Type-Safe Payload:</b> Plaintext is prefixed with resource scope (e.g. {@code course:101},
 *       {@code assessment:6098}) to prevent cross-resource token substitution attacks.</li>
 *   <li><b>OpenSSL Interoperability:</b> Standard OpenSSL 3.x EVP-compatible parameters and key derivation.</li>
 * </ul>
 *
 * <h3>Binary Token Format (Version 0x01):</h3>
 * <pre>
 * [0]:        Version (1 byte, 0x01)
 * [1..16]:    Salt (16 bytes, CSPRNG)
 * [17..28]:   Nonce / IV (12 bytes, CSPRNG)
 * [29..N-16]: Ciphertext (N - 45 bytes)
 * [N-15..N]:  Authentication Tag (16 bytes)
 * </pre>
 */
@Service
public class UrlEncryptionService {

    private static final Logger log = LoggerFactory.getLogger(UrlEncryptionService.class);

    public static final byte FORMAT_VERSION_1 = 0x01;
    public static final int SALT_LENGTH_BYTES = 16;
    public static final int NONCE_LENGTH_BYTES = 12;
    public static final int TAG_LENGTH_BYTES = 16;
    public static final int TAG_LENGTH_BITS = 128;
    public static final int MIN_TOKEN_BINARY_LENGTH = 1 + SALT_LENGTH_BYTES + NONCE_LENGTH_BYTES + 1 + TAG_LENGTH_BYTES;

    public static final String COURSE_PREFIX = "course:";
    public static final String ASSESSMENT_PREFIX = "assessment:";
    public static final String QUIZ_PREFIX = "quiz:";
    private static final byte[] HKDF_INFO_V1 = "lap-url-encryption-v1".getBytes(StandardCharsets.UTF_8);

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final byte[] masterSecretBytes;
    private final byte activeVersion;

    private static volatile UrlEncryptionService instance;

    public UrlEncryptionService(
            @Value("${app.url-encryption.secret:c78f9a2e1d4b6c8e3f0a5b7d9e1f3a5c7b9d1e3f5a7c9b1d3e5f7a9b1c3d5e7f}") String masterSecret,
            @Value("${app.url-encryption.version:1}") int version) {
        if (masterSecret == null || masterSecret.trim().length() < 32) {
            throw new IllegalStateException("app.url-encryption.secret must be at least 32 characters of high-entropy key material");
        }
        this.masterSecretBytes = masterSecret.trim().getBytes(StandardCharsets.UTF_8);
        this.activeVersion = (byte) version;
        UrlEncryptionService.instance = this;
        log.info("UrlEncryptionService initialized successfully (version: {}, secret length: {} bytes)",
                activeVersion, masterSecretBytes.length);
    }

    // ─── Public Instance API ────────────────────────────────────────────────

    /**
     * Encrypts an internal numeric courseId into an opaque, URL-safe authenticated token.
     */
    public String encryptCourseId(Integer courseId) {
        if (courseId == null) {
            return null;
        }
        return encryptPayload(COURSE_PREFIX + courseId);
    }

    /**
     * Decrypts and authenticates an opaque token, validating that it was minted for a course.
     *
     * @throws InvalidEncryptedTokenException if the token is tampered, malformed, or for a different resource
     */
    public Integer decryptCourseId(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String payload = decryptPayload(token);
        if (!payload.startsWith(COURSE_PREFIX)) {
            log.warn("Resource type mismatch: expected course token but got: {}",
                    payload.length() > 15 ? payload.substring(0, 15) + "..." : payload);
            throw new InvalidEncryptedTokenException("Invalid identifier token: resource type mismatch");
        }
        String idStr = payload.substring(COURSE_PREFIX.length());
        try {
            return Integer.parseInt(idStr);
        } catch (NumberFormatException e) {
            throw new InvalidEncryptedTokenException("Malformed course identifier payload");
        }
    }

    /**
     * Encrypts an internal numeric assessmentId into an opaque, URL-safe authenticated token.
     */
    public String encryptAssessmentId(Long assessmentId) {
        if (assessmentId == null) {
            return null;
        }
        return encryptPayload(ASSESSMENT_PREFIX + assessmentId);
    }

    /**
     * Decrypts and authenticates an opaque token, validating that it was minted for an assessment.
     *
     * @throws InvalidEncryptedTokenException if the token is tampered, malformed, or for a different resource
     */
    public Long decryptAssessmentId(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String payload = decryptPayload(token);
        if (!payload.startsWith(ASSESSMENT_PREFIX)) {
            log.warn("Resource type mismatch: expected assessment token but got: {}",
                    payload.length() > 15 ? payload.substring(0, 15) + "..." : payload);
            throw new InvalidEncryptedTokenException("Invalid identifier token: resource type mismatch");
        }
        String idStr = payload.substring(ASSESSMENT_PREFIX.length());
        try {
            return Long.parseLong(idStr);
        } catch (NumberFormatException e) {
            throw new InvalidEncryptedTokenException("Malformed assessment identifier payload");
        }
    }

    /**
     * Encrypts an internal numeric quizId into an opaque, URL-safe authenticated token.
     */
    public String encryptQuizId(Long quizId) {
        if (quizId == null) {
            return null;
        }
        return encryptPayload(QUIZ_PREFIX + quizId);
    }

    /**
     * Decrypts and authenticates an opaque token, validating that it was minted for a quiz.
     *
     * @throws InvalidEncryptedTokenException if the token is tampered, malformed, or for a different resource
     */
    public Long decryptQuizId(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String payload = decryptPayload(token);
        if (!payload.startsWith(QUIZ_PREFIX)) {
            log.warn("Resource type mismatch: expected quiz token but got: {}",
                    payload.length() > 15 ? payload.substring(0, 15) + "..." : payload);
            throw new InvalidEncryptedTokenException("Invalid identifier token: resource type mismatch");
        }
        String idStr = payload.substring(QUIZ_PREFIX.length());
        try {
            return Long.parseLong(idStr);
        } catch (NumberFormatException e) {
            throw new InvalidEncryptedTokenException("Malformed quiz identifier payload");
        }
    }

    /**
     * Decrypts any valid URL encryption token and returns the underlying payload and resource type.
     */
    public DecryptedResource decryptAny(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        String payload = decryptPayload(token);
        if (payload.startsWith(COURSE_PREFIX)) {
            Long id = Long.parseLong(payload.substring(COURSE_PREFIX.length()));
            return new DecryptedResource("course", id);
        } else if (payload.startsWith(ASSESSMENT_PREFIX)) {
            Long id = Long.parseLong(payload.substring(ASSESSMENT_PREFIX.length()));
            return new DecryptedResource("assessment", id);
        } else if (payload.startsWith(QUIZ_PREFIX)) {
            Long id = Long.parseLong(payload.substring(QUIZ_PREFIX.length()));
            return new DecryptedResource("quiz", id);
        } else {
            int colonIdx = payload.indexOf(':');
            if (colonIdx > 0) {
                String type = payload.substring(0, colonIdx);
                Long id = Long.parseLong(payload.substring(colonIdx + 1));
                return new DecryptedResource(type, id);
            }
            throw new InvalidEncryptedTokenException("Unrecognized resource payload format");
        }
    }

    /**
     * Checks if a string has the structure of an encrypted URL token.
     */
    public boolean isEncryptedToken(String value) {
        if (value == null || value.length() < 50) {
            return false;
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(value);
            return decoded.length >= MIN_TOKEN_BINARY_LENGTH && decoded[0] == FORMAT_VERSION_1;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // ─── Static Bridge API (for Models, DTOs, and Serialization) ─────────────

    public static String encryptCourseStatic(Integer courseId) {
        UrlEncryptionService svc = instance;
        return svc != null ? svc.encryptCourseId(courseId) : (courseId != null ? String.valueOf(courseId) : null);
    }

    public static Integer decryptCourseStatic(String token) {
        UrlEncryptionService svc = instance;
        if (svc != null) {
            return svc.decryptCourseId(token);
        }
        if (token != null && token.matches("^[0-9]+$")) {
            return Integer.parseInt(token);
        }
        throw new IllegalStateException("UrlEncryptionService is not initialized");
    }

    public static String encryptAssessmentStatic(Long assessmentId) {
        UrlEncryptionService svc = instance;
        return svc != null ? svc.encryptAssessmentId(assessmentId) : (assessmentId != null ? String.valueOf(assessmentId) : null);
    }

    public static Long decryptAssessmentStatic(String token) {
        UrlEncryptionService svc = instance;
        if (svc != null) {
            return svc.decryptAssessmentId(token);
        }
        if (token != null && token.matches("^[0-9]+$")) {
            return Long.parseLong(token);
        }
        throw new IllegalStateException("UrlEncryptionService is not initialized");
    }

    public static String encryptQuizStatic(Long quizId) {
        UrlEncryptionService svc = instance;
        return svc != null ? svc.encryptQuizId(quizId) : (quizId != null ? String.valueOf(quizId) : null);
    }

    public static Long decryptQuizStatic(String token) {
        UrlEncryptionService svc = instance;
        if (svc != null) {
            return svc.decryptQuizId(token);
        }
        if (token != null && token.matches("^[0-9]+$")) {
            return Long.parseLong(token);
        }
        throw new IllegalStateException("UrlEncryptionService is not initialized");
    }

    public static Long decryptAssessmentOrQuizStatic(String token) {
        UrlEncryptionService svc = instance;
        if (svc != null) {
            try {
                String payload = svc.decryptPayload(token);
                if (payload.startsWith(ASSESSMENT_PREFIX)) {
                    return Long.parseLong(payload.substring(ASSESSMENT_PREFIX.length()));
                } else if (payload.startsWith(QUIZ_PREFIX)) {
                    return Long.parseLong(payload.substring(QUIZ_PREFIX.length()));
                }
                throw new InvalidEncryptedTokenException("Invalid identifier token: resource type mismatch");
            } catch (InvalidEncryptedTokenException e) {
                throw e;
            } catch (Exception ignored) {
                // fall through to numeric parsing / error
            }
        }
        if (token != null && token.matches("^[0-9]+$")) {
            return Long.parseLong(token);
        }
        throw new InvalidEncryptedTokenException("Invalid identifier token: unrecognized or corrupted token");
    }

    public static UrlEncryptionService getInstance() {
        return instance;
    }

    // ─── Cryptographic Implementation (AES-256-GCM + HKDF-SHA256) ───────────

    private String encryptPayload(String plaintext) {
        try {
            byte[] salt = new byte[SALT_LENGTH_BYTES];
            SECURE_RANDOM.nextBytes(salt);

            byte[] nonce = new byte[NONCE_LENGTH_BYTES];
            SECURE_RANDOM.nextBytes(nonce);

            // Derive 256-bit AES key via HKDF-SHA256 from masterSecret + salt
            byte[] derivedKey = hkdfDeriveKey(masterSecretBytes, salt, HKDF_INFO_V1, 32);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            SecretKeySpec keySpec = new SecretKeySpec(derivedKey, "AES");
            GCMParameterSpec gcmSpec = new GCMParameterSpec(TAG_LENGTH_BITS, nonce);
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, gcmSpec);

            byte[] plaintextBytes = plaintext.getBytes(StandardCharsets.UTF_8);
            byte[] cipherTextWithTag = cipher.doFinal(plaintextBytes);

            // Pack: [version (1)] + [salt (16)] + [nonce (12)] + [cipherTextWithTag (N)]
            byte[] tokenBytes = new byte[1 + SALT_LENGTH_BYTES + NONCE_LENGTH_BYTES + cipherTextWithTag.length];
            tokenBytes[0] = activeVersion;
            System.arraycopy(salt, 0, tokenBytes, 1, SALT_LENGTH_BYTES);
            System.arraycopy(nonce, 0, tokenBytes, 1 + SALT_LENGTH_BYTES, NONCE_LENGTH_BYTES);
            System.arraycopy(cipherTextWithTag, 0, tokenBytes, 1 + SALT_LENGTH_BYTES + NONCE_LENGTH_BYTES, cipherTextWithTag.length);

            return Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        } catch (GeneralSecurityException ex) {
            log.error("Cryptographic error during URL identifier encryption: {}", ex.getMessage());
            throw new IllegalStateException("Failed to generate encrypted identifier", ex);
        }
    }

    private String decryptPayload(String token) {
        byte[] tokenBytes;
        try {
            tokenBytes = Base64.getUrlDecoder().decode(token.trim());
        } catch (IllegalArgumentException e) {
            throw new InvalidEncryptedTokenException("Malformed Base64 in identifier token");
        }

        if (tokenBytes.length < MIN_TOKEN_BINARY_LENGTH) {
            throw new InvalidEncryptedTokenException("Identifier token length is too short");
        }

        byte version = tokenBytes[0];
        if (version != FORMAT_VERSION_1) {
            throw new InvalidEncryptedTokenException("Unsupported identifier token version: " + (version & 0xFF));
        }

        byte[] salt = new byte[SALT_LENGTH_BYTES];
        System.arraycopy(tokenBytes, 1, salt, 0, SALT_LENGTH_BYTES);

        byte[] nonce = new byte[NONCE_LENGTH_BYTES];
        System.arraycopy(tokenBytes, 1 + SALT_LENGTH_BYTES, nonce, 0, NONCE_LENGTH_BYTES);

        int ctTagOffset = 1 + SALT_LENGTH_BYTES + NONCE_LENGTH_BYTES;
        int ctTagLength = tokenBytes.length - ctTagOffset;
        byte[] cipherTextWithTag = new byte[ctTagLength];
        System.arraycopy(tokenBytes, ctTagOffset, cipherTextWithTag, 0, ctTagLength);

        try {
            byte[] derivedKey = hkdfDeriveKey(masterSecretBytes, salt, HKDF_INFO_V1, 32);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            SecretKeySpec keySpec = new SecretKeySpec(derivedKey, "AES");
            GCMParameterSpec gcmSpec = new GCMParameterSpec(TAG_LENGTH_BITS, nonce);
            cipher.init(Cipher.DECRYPT_MODE, keySpec, gcmSpec);

            byte[] decrypted = cipher.doFinal(cipherTextWithTag);
            return new String(decrypted, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException ex) {
            log.warn("URL identifier authentication failed (tampered token or wrong key): {}", ex.getMessage());
            throw new InvalidEncryptedTokenException("Identifier token verification failed (tampered or corrupted token)");
        }
    }

    // ─── Standard RFC 5869 HKDF-SHA256 Key Derivation ───────────────────────

    /**
     * Standard RFC 5869 HKDF-Extract and HKDF-Expand with HMAC-SHA-256.
     * Fully compatible with OpenSSL EVP_KDF HKDF.
     */
    public static byte[] hkdfDeriveKey(byte[] ikm, byte[] salt, byte[] info, int length) throws GeneralSecurityException {
        byte[] prk = hkdfExtract(salt, ikm);
        return hkdfExpand(prk, info, length);
    }

    public static byte[] hkdfExtract(byte[] salt, byte[] ikm) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        if (salt == null || salt.length == 0) {
            salt = new byte[32]; // HashLen zeros per RFC 5869
        }
        mac.init(new SecretKeySpec(salt, "HmacSHA256"));
        return mac.doFinal(ikm);
    }

    public static byte[] hkdfExpand(byte[] prk, byte[] info, int length) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(prk, "HmacSHA256"));
        byte[] t = new byte[0];
        byte[] okm = new byte[length];
        int offset = 0;
        byte counter = 1;
        while (offset < length) {
            mac.update(t);
            if (info != null && info.length > 0) {
                mac.update(info);
            }
            mac.update(counter);
            t = mac.doFinal();
            int bytesToCopy = Math.min(t.length, length - offset);
            System.arraycopy(t, 0, okm, offset, bytesToCopy);
            offset += bytesToCopy;
            counter++;
        }
        return okm;
    }

    // ─── Supporting Record ──────────────────────────────────────────────────

    public record DecryptedResource(String type, Long id) {}
}

