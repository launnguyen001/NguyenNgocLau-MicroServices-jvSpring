package com.example.order_service.exception;

import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class OrderApiExceptionHandler {
  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<?> status(ResponseStatusException exception) {
    var status = exception.getStatusCode();
    return ResponseEntity.status(status).body(Map.of(
      "timestamp", Instant.now(),
      "status", status.value(),
      "error", status.toString(),
      "message", exception.getReason() == null ? "Request failed." : exception.getReason()
    ));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<?> invalid(MethodArgumentNotValidException exception) {
    String message = exception.getBindingResult().getFieldErrors().stream()
      .map(error -> error.getField() + ": " + error.getDefaultMessage())
      .collect(Collectors.joining("; "));
    return ResponseEntity.badRequest().body(Map.of(
      "timestamp", Instant.now(), "status", 400, "error", "Bad Request", "message", message
    ));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<?> unreadable(HttpMessageNotReadableException exception) {
    return ResponseEntity.badRequest().body(Map.of(
      "timestamp", Instant.now(), "status", 400, "error", "Bad Request",
      "message", "Request JSON is invalid or contains null for a required field."
    ));
  }
}
