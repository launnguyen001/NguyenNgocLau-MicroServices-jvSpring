package com.example.user_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthDtos {
  private AuthDtos() {}

  public record RegisterRequest(
    @Email @Size(max = 320) String email,
    @Pattern(regexp = "^\\\\+[1-9][0-9]{7,14}$", message = "Phone must use E.164 format") String phoneE164,
    @NotBlank @Size(max = 120) String displayName,
    @NotBlank @Size(min = 10, max = 72, message = "Password must contain 10 to 72 characters") String password
  ) {}

  // Existing clients can continue sending email; phoneE164 is also accepted.
  public record LoginRequest(
    @Email @Size(max = 320) String email,
    @Pattern(regexp = "^\\\\+[1-9][0-9]{7,14}$") String phoneE164,
    @NotBlank String password
  ) {}

  public record ChangePasswordRequest(
    @NotBlank String currentPassword,
    @NotBlank @Size(min = 10, max = 72) String newPassword
  ) {}

  public record TokenResponse(String accessToken, String tokenType, long expiresInSeconds) {}
}
