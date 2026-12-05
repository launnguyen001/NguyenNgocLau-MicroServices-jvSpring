package com.example.user_service.exception;

import java.time.Instant;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler(ResourceNotFoundException.class)
  ResponseEntity<?> notFound(ResourceNotFoundException e) {
    return ResponseEntity.status(404).body(body("NOT_FOUND", e.getMessage()));
  }

  @ExceptionHandler(ConflictException.class)
  ResponseEntity<?> conflict(ConflictException e) {
    return ResponseEntity.status(409).body(body("CONFLICT", e.getMessage()));
  }

  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<?> unauthorized(AuthenticationException e) {
    return ResponseEntity.status(401).body(body("UNAUTHORIZED", "Invalid credentials or inactive account."));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<?> invalid(MethodArgumentNotValidException e) {
    return ResponseEntity.badRequest()
        .body(
            body(
                "VALIDATION_ERROR",
                e.getBindingResult().getFieldErrors().stream()
                    .map(x -> x.getField() + ": " + x.getDefaultMessage())
                    .toList()
                    .toString()));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<?> integrity(DataIntegrityViolationException e) {
    return ResponseEntity.status(409)
        .body(body("DATA_CONFLICT", "The operation violates a database constraint."));
  }

  private Map<String, Object> body(String c, String m) {
    return Map.of("timestamp", Instant.now(), "code", c, "message", m);
  }
}
