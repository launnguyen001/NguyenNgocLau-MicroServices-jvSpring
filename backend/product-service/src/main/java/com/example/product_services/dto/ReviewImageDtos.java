package com.example.product_services.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class ReviewImageDtos {

  private ReviewImageDtos() {}

  public record CreateRequest(
    @NotNull UUID reviewId,
    @NotBlank String imageUrl,
    @Size(max = 500) String altText,
    @Min(0) int displayOrder
  ) {}

  public record UpdateRequest(
    @NotBlank String imageUrl,
    @Size(max = 500) String altText,
    @Min(0) int displayOrder
  ) {}

  public record Response(
    UUID id,
    UUID reviewId,
    String imageUrl,
    String altText,
    int displayOrder,
    Instant createdAt
  ) {}
}
