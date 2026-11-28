package com.miniprojects.learnandassessportal.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Validates cryptographic interoperability between Java's AES-256-GCM / HKDF implementation
 * and OpenSSL 3.x EVP cryptographic APIs.
 */
class OpenSslUrlEncryptionCompatibilityTest {

    private static final String MASTER_SECRET = "MySuperSecureMasterSecretKey1234";

    @Test
    @DisplayName("Deterministic test vector: Java HKDF key derivation matches OpenSSL HKDF byte-for-byte")
    void testHkdfKeyDerivationAgainstOpenSslVector() throws Exception {
        byte[] secret = MASTER_SECRET.getBytes(StandardCharsets.UTF_8);
        byte[] salt = HexFormat.of().parseHex("0102030405060708090a0b0c0d0e0f10");
        byte[] info = "lap-url-encryption-v1".getBytes(StandardCharsets.UTF_8);

        byte[] derivedKey = UrlEncryptionService.hkdfDeriveKey(secret, salt, info, 32);
        String keyHex = HexFormat.of().formatHex(derivedKey).toUpperCase();

        // Exact OpenSSL 3.5.5 EVP_KDF output:
        // openssl kdf -keylen 32 -kdfopt digest:SHA256 -kdfopt key:MySuperSecureMasterSecretKey1234 -kdfopt hexsalt:0102030405060708090a0b0c0d0e0f10 -kdfopt info:lap-url-encryption-v1 HKDF
        assertEquals("3F21264126FDC5F711807335AC0EA4AE23377F36C85A3FF7F6489FF1B4956BA7", keyHex);
    }

    @Test
    @DisplayName("Deterministic test vector: Java AES-256-GCM matches OpenSSL EVP ciphertext and tag")
    void testAesGcmCiphertextAgainstOpenSslVector() throws Exception {
        byte[] key = HexFormat.of().parseHex("3F21264126FDC5F711807335AC0EA4AE23377F36C85A3FF7F6489FF1B4956BA7");
        byte[] iv = HexFormat.of().parseHex("11223344556677889900aabb");
        byte[] plaintext = "course:101".getBytes(StandardCharsets.UTF_8);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        byte[] ctAndTag = cipher.doFinal(plaintext);

        // OpenSSL EVP generated ciphertext (10 bytes) + auth tag (16 bytes)
        String hexResult = HexFormat.of().formatHex(ctAndTag).toUpperCase();
        assertEquals("8AAF1653B96960A96668503210D13934DC98D4D7D697DF495070", hexResult);
    }

    @Test
    @DisplayName("Live Cross-Process: Java generates token -> Python/OpenSSL EVP decrypts")
    void testJavaEncryptOpenSslDecrypt() throws Exception {
        UrlEncryptionService service = new UrlEncryptionService(MASTER_SECRET, 1);
        String token = service.encryptCourseId(101);

        // Execute Python using cryptography library (wrapping OpenSSL 3.5.5 EVP_aes_256_gcm)
        ProcessBuilder pb = new ProcessBuilder("python3", "-c",
                "import sys, base64\n" +
                "from cryptography.hazmat.primitives.kdf.hkdf import HKDF\n" +
                "from cryptography.hazmat.primitives import hashes\n" +
                "from cryptography.hazmat.primitives.ciphers.aead import AESGCM\n" +
                "token = sys.argv[1]\n" +
                "raw = base64.urlsafe_b64decode(token + '=' * (-len(token) % 4))\n" +
                "salt = raw[1:17]\n" +
                "iv = raw[17:29]\n" +
                "ct_tag = raw[29:]\n" +
                "key = HKDF(algorithm=hashes.SHA256(), length=32, salt=salt, info=b'lap-url-encryption-v1').derive(b'MySuperSecureMasterSecretKey1234')\n" +
                "pt = AESGCM(key).decrypt(iv, ct_tag, None)\n" +
                "print(pt.decode('utf-8'))\n",
                token
        );
        Process process = pb.start();
        String output;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            output = reader.readLine();
        }
        int exitCode = process.waitFor();
        assertEquals(0, exitCode, "Python/OpenSSL decryption process failed");
        assertEquals("course:101", output, "OpenSSL decrypted payload did not match original plaintext");
    }

    @Test
    @DisplayName("Live Cross-Process: Python/OpenSSL EVP encrypts -> Java decrypts")
    void testOpenSslEncryptJavaDecrypt() throws Exception {
        // Execute Python/OpenSSL to mint a valid token
        ProcessBuilder pb = new ProcessBuilder("python3", "-c",
                "import os, base64\n" +
                "from cryptography.hazmat.primitives.kdf.hkdf import HKDF\n" +
                "from cryptography.hazmat.primitives import hashes\n" +
                "from cryptography.hazmat.primitives.ciphers.aead import AESGCM\n" +
                "secret = b'MySuperSecureMasterSecretKey1234'\n" +
                "salt = os.urandom(16)\n" +
                "iv = os.urandom(12)\n" +
                "key = HKDF(algorithm=hashes.SHA256(), length=32, salt=salt, info=b'lap-url-encryption-v1').derive(secret)\n" +
                "ct_tag = AESGCM(key).encrypt(iv, b'assessment:7777', None)\n" +
                "token_bytes = bytes([1]) + salt + iv + ct_tag\n" +
                "print(base64.urlsafe_b64encode(token_bytes).decode('ascii').rstrip('='))\n"
        );
        Process process = pb.start();
        String pythonToken;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            pythonToken = reader.readLine();
        }
        int exitCode = process.waitFor();
        assertEquals(0, exitCode, "Python/OpenSSL encryption process failed");
        assertNotNull(pythonToken);

        // Decrypt in Java
        UrlEncryptionService service = new UrlEncryptionService(MASTER_SECRET, 1);
        Long assessmentId = service.decryptAssessmentId(pythonToken);
        assertEquals(7777L, assessmentId, "Java failed to decrypt token generated by OpenSSL");
    }

    @Test
    @DisplayName("Live Cross-Process: Java generates Quiz token -> Python/OpenSSL EVP decrypts")
    void testJavaEncryptQuizOpenSslDecrypt() throws Exception {
        UrlEncryptionService service = new UrlEncryptionService(MASTER_SECRET, 1);
        String token = service.encryptQuizId(456L);

        ProcessBuilder pb = new ProcessBuilder("python3", "-c",
                "import sys, base64\n" +
                "from cryptography.hazmat.primitives.kdf.hkdf import HKDF\n" +
                "from cryptography.hazmat.primitives import hashes\n" +
                "from cryptography.hazmat.primitives.ciphers.aead import AESGCM\n" +
                "token = sys.argv[1]\n" +
                "raw = base64.urlsafe_b64decode(token + '=' * (-len(token) % 4))\n" +
                "salt = raw[1:17]\n" +
                "iv = raw[17:29]\n" +
                "ct_tag = raw[29:]\n" +
                "key = HKDF(algorithm=hashes.SHA256(), length=32, salt=salt, info=b'lap-url-encryption-v1').derive(b'MySuperSecureMasterSecretKey1234')\n" +
                "pt = AESGCM(key).decrypt(iv, ct_tag, None)\n" +
                "print(pt.decode('utf-8'))\n",
                token
        );
        Process process = pb.start();
        String output;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            output = reader.readLine();
        }
        int exitCode = process.waitFor();
        assertEquals(0, exitCode, "Python/OpenSSL decryption process failed");
        assertEquals("quiz:456", output, "OpenSSL decrypted payload did not match expected quiz:456");
    }

    @Test
    @DisplayName("Live Cross-Process: Python/OpenSSL EVP encrypts Quiz token -> Java decrypts")
    void testOpenSslEncryptQuizJavaDecrypt() throws Exception {
        ProcessBuilder pb = new ProcessBuilder("python3", "-c",
                "import os, base64\n" +
                "from cryptography.hazmat.primitives.kdf.hkdf import HKDF\n" +
                "from cryptography.hazmat.primitives import hashes\n" +
                "from cryptography.hazmat.primitives.ciphers.aead import AESGCM\n" +
                "secret = b'MySuperSecureMasterSecretKey1234'\n" +
                "salt = os.urandom(16)\n" +
                "iv = os.urandom(12)\n" +
                "key = HKDF(algorithm=hashes.SHA256(), length=32, salt=salt, info=b'lap-url-encryption-v1').derive(secret)\n" +
                "ct_tag = AESGCM(key).encrypt(iv, b'quiz:9876', None)\n" +
                "token_bytes = bytes([1]) + salt + iv + ct_tag\n" +
                "print(base64.urlsafe_b64encode(token_bytes).decode('ascii').rstrip('='))\n"
        );
        Process process = pb.start();
        String pythonToken;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            pythonToken = reader.readLine();
        }
        int exitCode = process.waitFor();
        assertEquals(0, exitCode, "Python/OpenSSL encryption process failed");
        assertNotNull(pythonToken);

        UrlEncryptionService service = new UrlEncryptionService(MASTER_SECRET, 1);
        Long quizId = service.decryptQuizId(pythonToken);
        assertEquals(9876L, quizId, "Java failed to decrypt quiz token generated by OpenSSL");
    }
}
