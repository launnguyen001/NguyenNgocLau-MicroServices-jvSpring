package com.example.user_service.controller;

import com.example.user_service.dto.*;
import com.example.user_service.service.SellerAccessGuard;
import com.example.user_service.service.SellerService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/sellers")
public class SellerController {
  private final SellerService service;
  private final SellerAccessGuard access;
  public SellerController(SellerService s, SellerAccessGuard access) { service = s; this.access = access; }

  @PostMapping
  public ResponseEntity<SellerResponse> create(@AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody SellerCreateRequest r) {
    UUID actorId = UUID.fromString(jwt.getSubject());
    UUID ownerId = access.isAdmin(jwt) && r.ownerUserId() != null ? r.ownerUserId() : actorId;
    var ownedRequest = new SellerCreateRequest(r.slug(), r.displayName(), r.legalName(), ownerId);
    var v = service.create(ownedRequest);
    return ResponseEntity.created(java.net.URI.create("/api/v1/sellers/" + v.id())).body(v);
  }

  @GetMapping
  public Page<SellerPublicResponse> list(@PageableDefault(size = 20, sort = "createdAt",
      direction = Sort.Direction.DESC) Pageable p) {
    return service.list(p).map(SellerPublicResponse::from);
  }

  @GetMapping("/{id}")
  public SellerPublicResponse get(@PathVariable UUID id) {
    return SellerPublicResponse.from(service.get(id));
  }

  @GetMapping("/{id}/contact")
  public SellerContactResponse contact(@PathVariable UUID id) {
    return service.getContact(id);
  }

  @PutMapping("/{id}")
  public SellerResponse update(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody SellerUpdateRequest r) {
    access.requirePermission(id, jwt, "seller:profile:manage");
    SellerUpdateRequest safeRequest = access.isAdmin(jwt) ? r :
      new SellerUpdateRequest(r.displayName(), r.legalName(), null, null);
    return service.update(id, safeRequest);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> close(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
    if (!access.isAdmin(jwt)) throw new AccessDeniedException("Only ADMIN can close a seller account.");
    service.close(id);
    return ResponseEntity.noContent().build();
  }
}
