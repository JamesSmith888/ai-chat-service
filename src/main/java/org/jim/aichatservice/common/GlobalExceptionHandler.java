package org.jim.aichatservice.common;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.common.exception.UnauthorizedException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Global exception mapper.
 *
 * <p>Security policy: never expose stack traces, exception class names, or
 * implementation-detail messages to clients (OWASP A04 / A09).  Instead, generate
 * a short {@code errorId} that operators can correlate with server logs.</p>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadRequest(BadRequestException ex) {
        log.warn("Bad request, reason={}", ex.getMessage());
        return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnauthorized(UnauthorizedException ex) {
        log.warn("Unauthorized, reason={}", ex.getMessage());
        return ResponseEntity.status(401).body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        // Field name + default message are intentionally returned to clients to aid
        // form-level UX; this is acceptable because field names mirror the published
        // request DTO and are not considered secret.  Bean Validation never includes
        // user-supplied content here, so no XSS risk via this channel.
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining(", "));
        log.warn("Validation failed, errors={}", message);
        return ResponseEntity.badRequest().body(ApiResponse.error(message));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolation(ConstraintViolationException ex) {
        log.warn("Constraint violation, errors={}", ex.getMessage());
        return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception ex) {
        // Generate a short correlation id, log full stack trace server-side, and return
        // a sanitised body to the client.  Clients should display the errorId so it can
        // be quoted to support without leaking internal class names / SQL fragments.
        String errorId = UUID.randomUUID().toString().substring(0, 8);
        log.error("Unexpected error [errorId={}] type={} message={}",
                errorId, ex.getClass().getSimpleName(), ex.getMessage(), ex);
        return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Internal server error (ref: " + errorId + ")"));
    }
}
