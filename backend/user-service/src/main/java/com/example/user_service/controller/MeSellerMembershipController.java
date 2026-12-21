package com.example.user_service.controller;

import com.example.user_service.dto.SellerMembershipDtos;
import com.example.user_service.service.SellerMembershipService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me")
public class MeSellerMembershipController {
  private final SellerMembershipService memberships;
  public MeSellerMembershipController(SellerMembershipService memberships) { this.memberships = memberships; }

  @GetMapping("/seller-memberships")
  public List<SellerMembershipDtos.MyMembershipResponse> mine(@AuthenticationPrincipal Jwt jwt) {
    return memberships.mine(UUID.fromString(jwt.getSubject()));
  }

  @GetMapping("/seller-invitations")
  public List<SellerMembershipDtos.MyMembershipResponse> invitations(@AuthenticationPrincipal Jwt jwt) {
    return memberships.invitations(UUID.fromString(jwt.getSubject()));
  }

  @PostMapping("/seller-invitations/{sellerId}/accept")
  public SellerMembershipDtos.MemberResponse accept(@PathVariable UUID sellerId,
      @AuthenticationPrincipal Jwt jwt) {
    return memberships.accept(sellerId, UUID.fromString(jwt.getSubject()));
  }
}
