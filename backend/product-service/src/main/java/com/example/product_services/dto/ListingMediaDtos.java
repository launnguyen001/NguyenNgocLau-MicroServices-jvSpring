package com.example.product_services.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class ListingMediaDtos {

  private ListingMediaDtos() {}

  public record CreateRequest(
    @NotNull UUID listingId,
    @NotBlank @Pattern(regexp = "IMAGE|VIDEO") String mediaType,
    @NotBlank String mediaUrl,
    String thumbnailUrl,
    @Size(max = 500) String altText,
    @Min(0) int displayOrder,
    boolean primary
  ) {}

  public record UpdateRequest(
    @NotBlank @Pattern(regexp = "IMAGE|VIDEO") String mediaType,
    @NotBlank String mediaUrl,
    String thumbnailUrl,
    @Size(max = 500) String altText,
    @Min(0) int displayOrder,
    boolean primary
  ) {}

  public record Response(
    UUID id,
    UUID listingId,
    String mediaType,
    String mediaUrl,
    String thumbnailUrl,
    String altText,
    int displayOrder,
    boolean primary,
    Instant createdAt,
    Instant updatedAt
  ) {}
}
