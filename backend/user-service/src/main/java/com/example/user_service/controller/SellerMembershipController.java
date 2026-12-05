package com.example.user_service.controller;

import com.example.user_service.enums.MembershipStatus;
import com.example.user_service.repository.SellerMembershipRepository;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/sellers/{sellerId}/members")
public class SellerMembershipController {

  private final SellerMembershipRepository memberships;

  public SellerMembershipController(SellerMembershipRepository memberships) {
    this.memberships = memberships;
  }

  @GetMapping("/{userId}/active")
  public boolean isActiveMember(
    @PathVariable UUID sellerId,
    @PathVariable UUID userId
  ) {
    return memberships.existsBySellerProfile_IdAndUser_IdAndMembershipStatus(
      sellerId,
      userId,
      MembershipStatus.ACTIVE
    );
  }
}
