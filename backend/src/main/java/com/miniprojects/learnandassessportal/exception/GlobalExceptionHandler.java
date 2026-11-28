package com.miniprojects.learnandassessportal.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> handleIllegalStateException(IllegalStateException ex) {
        log.warn("Conflict: {}", ex.getMessage());
        String msg = (ex.getMessage() != null && !ex.getMessage().isBlank())
                ? ex.getMessage()
                : "Operation could not be completed";
        return errorResponse(HttpStatus.CONFLICT, msg);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgumentException(IllegalArgumentException ex) {
        log.warn("Bad request: {}", ex.getMessage());
        return errorResponse(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    /**
     * Client-side data violations (a course title longer than its varchar column, a
     * NOT NULL field left out, a foreign key the caller bypassed) are the caller's
     * fault — but they are not all the same kind of mistake, and answering every one
     * with a vague 400 hid real state conflicts.
     *
     * <p>Mapped by MySQL error code, so the caller learns what actually went wrong:
     * <ul>
     *   <li><b>1451</b> parent row still referenced → <b>409</b>: the record is in use;
     *       deleting it would orphan (or has been refused to protect) dependent data.
     *       Not a malformed request — retrying unchanged will keep failing.</li>
     *   <li><b>1452</b> referenced row missing → <b>400</b> naming the constraint: the
     *       caller supplied an id that does not exist.</li>
     *   <li><b>1048</b> column cannot be null → <b>400</b> naming the column instead of
     *       an unactionable "invalid data".</li>
     *   <li><b>1062</b> duplicate entry → <b>409</b>: the row already exists.</li>
     *   <li><b>1406</b> data too long → <b>400</b> naming the column.</li>
     *   <li><b>3819</b> check constraint → <b>400</b> with the rule name.</li>
     * </ul>
     * Everything else keeps the previous generic 400.</p>
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        SQLException sql = findSqlException(ex);
        int code = sql == null ? 0 : sql.getErrorCode();
        String message = sql == null ? "" : String.valueOf(sql.getMessage());
        log.warn("Data integrity violation (MySQL code {}): {}", code, message);

        switch (code) {
            case 1451: {
                // "...CONSTRAINT `fk_x` FOREIGN KEY (`a`) REFERENCES `b` (`c`)"
                String table = extractAfter(message, "REFERENCES `");
                return errorResponse(HttpStatus.CONFLICT,
                        "This record is still referenced by other data"
                                + (table == null ? "" : " (" + table + ")")
                                + " and cannot be changed or deleted. Remove or reassign the dependent records first.");
            }
            case 1452:
                return errorResponse(HttpStatus.BAD_REQUEST,
                        "A referenced record does not exist — check the ids you supplied"
                                + (fkViolated(message) == null ? "" : " (" + fkViolated(message) + ")"));
            case 1048: {
                String column = extractAfter(message, "Column '");
                return errorResponse(HttpStatus.BAD_REQUEST,
                        (column == null ? "A required field" : "'" + column + "'")
                                + " is required and cannot be empty");
            }
            case 1062: {
                String value = extractAfter(message, "Duplicate entry '");
                return errorResponse(HttpStatus.CONFLICT,
                        "A record with that value already exists"
                                + (value == null ? "" : ": " + value));
            }
            case 1406: {
                String column = extractAfter(message, "Data too long for column '");
                return errorResponse(HttpStatus.BAD_REQUEST,
                        (column == null ? "A value" : "'" + column + "'")
                                + " is longer than the database allows");
            }
            case 3819:
                return errorResponse(HttpStatus.BAD_REQUEST,
                        "A data rule was violated" + (extractAfter(message, "Check constraint '") == null
                                ? "" : " (" + extractAfter(message, "Check constraint '") + ")"));
            default:
                return errorResponse(HttpStatus.BAD_REQUEST,
                        "Invalid data — a value is too long or violates a data constraint");
        }
    }

    private static SQLException findSqlException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof SQLException sql) {
                return sql;
            }
            current = current.getCause();
        }
        return null;
    }

    /** Returns the text between {@code token} and the next closing delimiter, or null. */
    private static String extractAfter(String message, String token) {
        int start = message.indexOf(token);
        if (start < 0) {
            return null;
        }
        start += token.length();
        int end = message.length();
        for (char delimiter : new char[] {'\'', '`', ')'}) {
            int index = message.indexOf(delimiter, start);
            if (index >= 0 && index < end) {
                end = index;
            }
        }
        String value = message.substring(start, end).trim();
        return value.isEmpty() ? null : value;
    }

    /** Pulls the constraint name out of a 1452 message, when present. */
    private static String fkViolated(String message) {
        String constraint = extractAfter(message, "CONSTRAINT `");
        return constraint == null ? null : "constraint " + constraint;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDenied(AccessDeniedException ex) {
        log.warn("Access denied: {}", ex.getMessage());
        return errorResponse(HttpStatus.FORBIDDEN, "You do not have permission to access this resource");
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handleRuntimeException(RuntimeException ex) {
        log.error("Unhandled runtime exception", ex);
        return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleResponseStatusException(ResponseStatusException ex) {
        log.warn("Request failed with status {}: {}", ex.getStatusCode(), ex.getReason());
        return errorResponse(ex.getStatusCode(), ex.getReason());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("Validation failed: {}", message);
        return errorResponse(HttpStatus.BAD_REQUEST,
                message.isBlank() ? "Validation failed" : message);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleMessageNotReadable(HttpMessageNotReadableException ex) {
        log.warn("Malformed request body: {}", ex.getMessage());
        return errorResponse(HttpStatus.BAD_REQUEST, "Malformed request body");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleMaxUploadSize(MaxUploadSizeExceededException ex) {
        log.warn("Upload exceeded size limit: {}", ex.getMessage());
        return errorResponse(HttpStatus.PAYLOAD_TOO_LARGE, "Uploaded file exceeds the allowed size limit");
    }

    // ─── Client-error mapping ─────────────────────────────────────
    // These Spring MVC exceptions previously fell through to the generic
    // Exception handler and surfaced as 500s (e.g. a missing X-Session-Token
    // header or a mistyped path produced "Internal server error" + a full stack
    // trace). They are all client mistakes — answer with the correct 4xx.

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<Map<String, String>> handleMissingHeader(MissingRequestHeaderException ex) {
        log.warn("Missing request header: {}", ex.getHeaderName());
        return errorResponse(HttpStatus.BAD_REQUEST, "Missing required header: " + ex.getHeaderName());
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, String>> handleMissingParam(MissingServletRequestParameterException ex) {
        log.warn("Missing request parameter: {}", ex.getParameterName());
        return errorResponse(HttpStatus.BAD_REQUEST, "Missing required parameter: " + ex.getParameterName());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        log.warn("Type mismatch on parameter {}: {}", ex.getName(), ex.getMessage());
        return errorResponse(HttpStatus.BAD_REQUEST, "Invalid value for parameter: " + ex.getName());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, String>> handleNoResource(NoResourceFoundException ex) {
        log.warn("No resource found: {}", ex.getResourcePath());
        return errorResponse(HttpStatus.NOT_FOUND, "Resource not found");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, String>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        log.warn("Method not supported: {}", ex.getMessage());
        return errorResponse(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed");
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, String>> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex) {
        log.warn("Media type not supported: {}", ex.getMessage());
        return errorResponse(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleGenericException(Exception ex) {
        log.error("Unhandled exception", ex);
        return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
    }

    private ResponseEntity<Map<String, String>> errorResponse(HttpStatusCode status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message == null ? "Unknown error" : message));
    }
}
