package com.example.product_services.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class ListingHighlightDtos {

  private ListingHighlightDtos() {}

  public record CreateRequest(
    @NotNull UUID listingId,
    @NotBlank @Size(max = 300) String content,
    @Min(0) int displayOrder
  ) {}

  public record UpdateRequest(
    @NotBlank @Size(max = 300) String content,
    @Min(0) int displayOrder
  ) {}

  public record Response(
    UUID id,
    UUID listingId,
    String content,
    int displayOrder,
    Instant createdAt,
    Instant updatedAt
  ) {}
}
