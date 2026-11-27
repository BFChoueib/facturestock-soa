package com.choueib.facturestock.config;

import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Central place where every error of the REST API is turned into one JSON format:
 * { "timestamp": ..., "status": 404, "message": "...", "errors": { field: message } }
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private ResponseEntity<Object> build(HttpStatusCode status, String message,
                                         Map<String, String> errors, HttpHeaders headers) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status.value());
        body.put("message", message);
        if (errors != null && !errors.isEmpty()) {
            body.put("errors", errors);
        }
        return ResponseEntity.status(status).headers(headers).body(body);
    }

    // Handles all standard Spring MVC errors (404, 405, 415, malformed JSON, ResponseStatusException...)
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body,
            HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        String message = null;
        if (ex instanceof ResponseStatusException rse) {
            message = rse.getReason();
        }
        if ((message == null || message.isBlank()) && body instanceof ProblemDetail pd) {
            message = pd.getDetail();
        }
        if (message == null || message.isBlank()) {
            HttpStatus resolved = HttpStatus.resolve(statusCode.value());
            message = resolved != null ? resolved.getReasonPhrase() : "Error";
        }
        return build(statusCode, message, null, headers);
    }

    // @Valid on a request body failed -> 400 with the list of wrong fields
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(fe -> errors.putIfAbsent(fe.getField(), fe.getDefaultMessage()));
        String message = "Validation failed: " + String.join("; ",
                errors.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).toList());
        return build(HttpStatus.BAD_REQUEST, message, errors, headers);
    }

    // Validation on path or query parameters -> 400
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Object> handleConstraint(ConstraintViolationException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getConstraintViolations()
                .forEach(v -> errors.put(v.getPropertyPath().toString(), v.getMessage()));
        return build(HttpStatus.BAD_REQUEST, "Validation failed", errors, new HttpHeaders());
    }

    // Duplicate value or record still used by another table -> 409
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Object> handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation: {}", ex.getMostSpecificCause().getMessage());
        return build(HttpStatus.CONFLICT,
                "Operation refused: duplicate value or record still in use", null, new HttpHeaders());
    }

    // Anything unexpected -> 500 without leaking internal details
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception ex) throws Exception {
        // security errors must keep going to Spring Security (401 / 403)
        if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException) {
            throw ex;
        }
        log.error("Unexpected error", ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error", null, new HttpHeaders());
    }
}