package com.example.user_service.exception;

/**
 * Thrown when credentials are missing, invalid, or the account is inactive. Mapped to HTTP 401
 * by {@link ApiExceptionHandler}.
 */
public class AuthenticationException extends RuntimeException {

  public AuthenticationException(String message) {
    super(message);
  }
}
