package com.example.user_service.controller;

import com.example.user_service.dto.*;
import com.example.user_service.service.UserService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {
  private final UserService service;
  public UserController(UserService s) { service = s; }

  @PostMapping
  public ResponseEntity<UserResponse> create(@Valid @RequestBody UserCreateRequest r) {
    var v = service.create(r);
    return ResponseEntity.created(java.net.URI.create("/api/v1/users/" + v.id())).body(v);
  }

  @GetMapping
  public Page<UserResponse> list(
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(defaultValue = "createdAt,desc") String sort) {
    if (page < 0 || size < 1 || size > 200) {
      throw new org.springframework.web.server.ResponseStatusException(
        HttpStatus.BAD_REQUEST, "page must be non-negative and size must be between 1 and 200");
    }

    String[] parts = sort.split(",", -1);
    if (parts.length < 1 || parts.length > 2) {
      throw new org.springframework.web.server.ResponseStatusException(
        HttpStatus.BAD_REQUEST, "sort must use property,direction format");
    }
    String property = switch (parts[0]) {
      case "displayName" -> "profile.displayName";
      case "email", "phoneE164", "accountStatus", "createdAt", "updatedAt" -> parts[0];
      default -> throw new org.springframework.web.server.ResponseStatusException(
        HttpStatus.BAD_REQUEST, "Unsupported user sort property: " + parts[0]);
    };
    Sort.Direction direction;
    try {
      direction = parts.length == 1 ? Sort.Direction.ASC : Sort.Direction.fromString(parts[1]);
    } catch (IllegalArgumentException ex) {
      throw new org.springframework.web.server.ResponseStatusException(
        HttpStatus.BAD_REQUEST, "Sort direction must be asc or desc");
    }
    return service.list(PageRequest.of(page, size, Sort.by(direction, property)));
  }

  @GetMapping("/{id}")
  public UserResponse get(@PathVariable UUID id) { return service.get(id); }

  @PutMapping("/{id}")
  public UserResponse update(@PathVariable UUID id, @Valid @RequestBody UserUpdateRequest r) {
    return service.update(id, r);
  }

  @PutMapping("/{id}/profile")
  public UserResponse profile(@PathVariable UUID id, @Valid @RequestBody UserProfileRequest r) {
    return service.updateProfile(id, r);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> close(@PathVariable UUID id) {
    service.close(id);
    return ResponseEntity.noContent().build();
  }
}
