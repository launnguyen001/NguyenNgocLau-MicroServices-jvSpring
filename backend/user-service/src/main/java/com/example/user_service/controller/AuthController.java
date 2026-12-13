package com.example.user_service.controller;

import com.example.user_service.dto.AuthDtos;
import com.example.user_service.service.AuthService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
  private final AuthService authService;
  public AuthController(AuthService authService) { this.authService = authService; }

  @PostMapping("/register")
  public ResponseEntity<AuthDtos.TokenResponse> register(@Valid @RequestBody AuthDtos.RegisterRequest request) {
    return ResponseEntity.status(201).body(authService.register(request));
  }

  @PostMapping("/login")
  public ResponseEntity<AuthDtos.TokenResponse> login(@Valid @RequestBody AuthDtos.LoginRequest request) {
    return ResponseEntity.ok(authService.login(request));
  }

  @PostMapping("/refresh")
  public ResponseEntity<AuthDtos.TokenResponse> refresh(@AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(authService.refresh(UUID.fromString(jwt.getSubject())));
  }

  @PostMapping("/change-password")
  public ResponseEntity<Void> changePassword(@AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody AuthDtos.ChangePasswordRequest request) {
    authService.changePassword(UUID.fromString(jwt.getSubject()), request);
    return ResponseEntity.noContent().build();
  }
}
