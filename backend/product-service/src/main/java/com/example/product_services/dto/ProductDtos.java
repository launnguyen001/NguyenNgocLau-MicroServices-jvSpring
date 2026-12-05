package com.example.product_services.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class ProductDtos {

  private ProductDtos() {}

  public record CreateRequest(
    @NotNull UUID brandId,
    @NotNull UUID categoryId,
    @NotBlank @Size(max = 240) String name,
    @NotBlank @Size(max = 260) String slug,
    String description
  ) {}

  public record UpdateRequest(
    @NotNull UUID brandId,
    @NotNull UUID categoryId,
    @NotBlank @Size(max = 240) String name,
    @NotBlank @Size(max = 260) String slug,
    String description
  ) {}

  public record Response(
    UUID id,
    UUID brandId,
    UUID categoryId,
    String name,
    String slug,
    String description,
    String approvalStatus,
    Instant createdAt,
    Instant updatedAt
  ) {}
}
