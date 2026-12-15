package com.example.product_services.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class ProductListingDtos {

  private ProductListingDtos() {}

  public record CreateRequest(
    @NotNull UUID productId,
    @NotNull UUID sellerId,
    @Size(max = 240) String title,
    String description
  ) {}

  public record UpdateRequest(
    @Size(max = 240) String title,
    String description
  ) {}

  public record Response(
    UUID id,
    UUID productId,
    UUID sellerId,
    String title,
    String description,
    String listingStatus,
    Instant createdAt,
    Instant updatedAt,
    String rejectionReason
  ) {}

  public record StatusRequest(
    @NotBlank @Pattern(regexp = "DRAFT|PENDING_REVIEW|APPROVED|REJECTED|PAUSED|SUSPENDED|ARCHIVED") String listingStatus,
    String rejectionReason
  ) {}
}
