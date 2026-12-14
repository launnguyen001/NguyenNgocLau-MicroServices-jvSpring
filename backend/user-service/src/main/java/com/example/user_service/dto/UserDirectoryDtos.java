package com.example.user_service.dto;

import java.util.UUID;

public final class UserDirectoryDtos {
  private UserDirectoryDtos() {}

  public record User(UUID userId, String displayName, String avatarUrl) {}
  public record SellerRecipient(UUID userId, String displayName, String avatarUrl, String memberRole) {}
}
