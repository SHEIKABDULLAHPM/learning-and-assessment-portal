package com.miniprojects.learnandassessportal.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Thrown when an encrypted URL identifier token is tampered, corrupted, expired,
 * malformed, or minted for a different resource type.
 *
 * <p>Always maps to HTTP 400 Bad Request to prevent information disclosure.
 */
public class InvalidEncryptedTokenException extends ResponseStatusException {

    public InvalidEncryptedTokenException(String reason) {
        super(HttpStatus.BAD_REQUEST, reason);
    }

    public InvalidEncryptedTokenException(String reason, Throwable cause) {
        super(HttpStatus.BAD_REQUEST, reason, cause);
    }
}

