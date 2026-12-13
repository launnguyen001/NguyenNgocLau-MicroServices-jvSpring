package com.example.user_service.controller;

import com.example.user_service.dto.*;
import com.example.user_service.service.UserService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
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
  public Page<UserResponse> list(@PageableDefault(size = 20, sort = "createdAt",
      direction = Sort.Direction.DESC) Pageable p) {
    return service.list(p);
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
