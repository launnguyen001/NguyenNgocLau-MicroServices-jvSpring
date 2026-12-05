package com.example.user_service.controller;

import com.example.user_service.dto.AuthDtos;
import com.example.user_service.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  @PostMapping("/login")
  public ResponseEntity<AuthDtos.TokenResponse> login(
    @Valid @RequestBody AuthDtos.LoginRequest request
  ) {
    return ResponseEntity.ok(authService.login(request));
  }
}
