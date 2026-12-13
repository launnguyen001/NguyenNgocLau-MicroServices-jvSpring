package com.example.product_services.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class CategoryDtos {

  private CategoryDtos() {}

  public record CreateRequest(
    UUID parentCategoryId,
    @NotBlank @Size(max = 160) String name,
    @NotBlank @Size(max = 180) String slug,
    String description,
    @Min(0) int displayOrder
  ) {}

  public record UpdateRequest(
    UUID parentCategoryId,
    @NotBlank @Size(max = 160) String name,
    @NotBlank @Size(max = 180) String slug,
    String description,
    Boolean active,
    @Min(0) Integer displayOrder
  ) {}

  public record Response(
    UUID id,
    UUID parentCategoryId,
    String name,
    String slug,
    String description,
    String approvalStatus,
    boolean active,
    int displayOrder,
    Instant createdAt,
    Instant updatedAt
  ) {}
}
