package com.example.user_service.dto;

import com.example.user_service.enums.MembershipRole;
import com.example.user_service.enums.MembershipStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class SellerMembershipDtos {
  private SellerMembershipDtos() {}

  public record InviteRequest(
    @Email @Size(max = 320) String email,
    @Pattern(regexp = "^\\+[1-9][0-9]{7,14}$", message = "Phone must use E.164 format") String phoneE164,
    @NotNull MembershipRole role
  ) {}

  public record RoleRequest(@NotNull MembershipRole role) {}
  public record StatusRequest(@NotNull MembershipStatus status) {}

  public record MemberResponse(
    UUID userId, String email, String displayName, MembershipRole role,
    MembershipStatus status, UUID invitedByUserId, Instant createdAt
  ) {}

  public record MyMembershipResponse(
    UUID sellerId, String slug, String displayName, String accountStatus,
    String verificationStatus, MembershipRole role, MembershipStatus status
  ) {}
}
