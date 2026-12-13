package com.example.user_service.controller;

import com.example.user_service.dto.SellerMembershipDtos;
import com.example.user_service.service.SellerMembershipService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sellers/{sellerId}/members")
public class SellerMembershipController {
  private final SellerMembershipService service;
  public SellerMembershipController(SellerMembershipService service) { this.service = service; }

  @GetMapping
  public List<SellerMembershipDtos.MemberResponse> list(@PathVariable UUID sellerId,
      @AuthenticationPrincipal Jwt jwt) {
    return service.list(sellerId, actorId(jwt));
  }

  @PostMapping
  public ResponseEntity<SellerMembershipDtos.MemberResponse> invite(@PathVariable UUID sellerId,
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SellerMembershipDtos.InviteRequest request) {
    return ResponseEntity.status(201).body(service.invite(sellerId, actorId(jwt), request));
  }

  @PatchMapping("/{userId}/role")
  public SellerMembershipDtos.MemberResponse changeRole(@PathVariable UUID sellerId,
      @PathVariable UUID userId, @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody SellerMembershipDtos.RoleRequest request) {
    return service.changeRole(sellerId, actorId(jwt), userId, request);
  }

  @PatchMapping("/{userId}/status")
  public SellerMembershipDtos.MemberResponse changeStatus(@PathVariable UUID sellerId,
      @PathVariable UUID userId, @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody SellerMembershipDtos.StatusRequest request) {
    return service.changeStatus(sellerId, actorId(jwt), userId, request);
  }

  @DeleteMapping("/{userId}")
  public ResponseEntity<Void> remove(@PathVariable UUID sellerId, @PathVariable UUID userId,
      @AuthenticationPrincipal Jwt jwt) {
    service.remove(sellerId, actorId(jwt), userId);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/{userId}/transfer-ownership")
  public SellerMembershipDtos.MemberResponse transfer(@PathVariable UUID sellerId,
      @PathVariable UUID userId, @AuthenticationPrincipal Jwt jwt) {
    return service.transferOwnership(sellerId, actorId(jwt), userId);
  }

  @GetMapping("/{userId}/permissions/{permissionCode}")
  public boolean hasPermission(@PathVariable UUID sellerId, @PathVariable UUID userId,
      @PathVariable String permissionCode, @AuthenticationPrincipal Jwt jwt) {
    boolean admin = jwt.getClaimAsStringList("roles") != null &&
      jwt.getClaimAsStringList("roles").contains("ADMIN");
    if (!admin && !actorId(jwt).equals(userId))
      throw new AccessDeniedException("A user may only query their own seller permissions.");
    return admin || service.hasPermission(sellerId, userId, permissionCode);
  }

  @GetMapping("/{userId}/active")
  public boolean isActiveMember(@PathVariable UUID sellerId, @PathVariable UUID userId,
      @AuthenticationPrincipal Jwt jwt) {
    boolean admin = jwt.getClaimAsStringList("roles") != null &&
      jwt.getClaimAsStringList("roles").contains("ADMIN");
    if (!admin && !actorId(jwt).equals(userId))
      throw new AccessDeniedException("A user may only query their own seller membership.");
    return admin || service.hasPermission(sellerId, userId, "listing:read")
      || service.hasPermission(sellerId, userId, "order:read");
  }

  private UUID actorId(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
