package com.example.product_services.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class BrandDtos {

  private BrandDtos() {}

  public record CreateRequest(
    @NotBlank @Size(max = 160) String name,
    @NotBlank @Size(max = 180) String slug,
    String description
  ) {}

  public record UpdateRequest(
    @NotBlank @Size(max = 160) String name,
    @NotBlank @Size(max = 180) String slug,
    String description,
    Boolean active
  ) {}

  public record Response(
    UUID id,
    String name,
    String slug,
    String description,
    String approvalStatus,
    boolean active,
    Instant createdAt,
    Instant updatedAt
  ) {}
}
