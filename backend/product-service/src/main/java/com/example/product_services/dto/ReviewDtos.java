package com.example.product_services.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class ReviewDtos {

  private ReviewDtos() {}

  public record CreateRequest(
    @NotNull UUID productId,
    UUID listingId,
    @NotNull UUID customerId,
    @NotNull UUID orderId,
    @Min(1) @Max(5) short rating,
    @Size(max = 200) String title,
    String body
  ) {}

  public record UpdateRequest(
    @Min(1) @Max(5) short rating,
    @Size(max = 200) String title,
    String body
  ) {}

  public record Response(
    UUID id,
    UUID productId,
    UUID listingId,
    UUID customerId,
    UUID orderId,
    short rating,
    String title,
    String body,
    String reviewStatus,
    Instant createdAt,
    Instant updatedAt
  ) {}
}
