package com.example.user_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ContactUpdateRequest(
  @Email @Size(max = 320) String email,
  @Pattern(regexp = "^\\+[1-9][0-9]{7,14}$", message = "Phone must use E.164 format") String phoneE164
) {}
