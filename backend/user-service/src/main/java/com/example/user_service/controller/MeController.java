package com.example.user_service.controller;

import com.example.user_service.dto.*;
import com.example.user_service.service.UserAddressService;
import com.example.user_service.service.UserService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {
  private final UserService users;
  private final UserAddressService addresses;

  public MeController(UserService users, UserAddressService addresses) {
    this.users = users;
    this.addresses = addresses;
  }

  @GetMapping
  public UserResponse me(@AuthenticationPrincipal Jwt jwt) { return users.get(actorId(jwt)); }

  @PutMapping("/contact")
  public UserResponse updateContact(@AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody ContactUpdateRequest request) {
    return users.updateContact(actorId(jwt), request);
  }

  @PutMapping("/profile")
  public UserResponse updateProfile(@AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody UserProfileRequest request) {
    return users.updateProfile(actorId(jwt), request);
  }

  @GetMapping("/addresses")
  public List<UserAddressResponse> addresses(@AuthenticationPrincipal Jwt jwt) {
    return addresses.list(actorId(jwt));
  }

  @GetMapping("/addresses/{addressId}")
  public UserAddressResponse getAddress(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID addressId) {
    return addresses.get(actorId(jwt), addressId);
  }

  @PostMapping("/addresses")
  public ResponseEntity<UserAddressResponse> addAddress(@AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody AddressRequest request) {
    UUID userId = actorId(jwt);
    UserAddressResponse created = addresses.create(userId, request);
    return ResponseEntity.created(URI.create("/api/v1/me/addresses/" + created.id())).body(created);
  }

  @PutMapping("/addresses/{addressId}")
  public UserAddressResponse updateAddress(@AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID addressId, @Valid @RequestBody AddressRequest request) {
    return addresses.update(actorId(jwt), addressId, request);
  }

  @DeleteMapping("/addresses/{addressId}")
  public ResponseEntity<Void> deleteAddress(@AuthenticationPrincipal Jwt jwt,
      @PathVariable UUID addressId) {
    addresses.delete(actorId(jwt), addressId);
    return ResponseEntity.noContent().build();
  }

  private UUID actorId(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
