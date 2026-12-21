package com.example.product_services.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class CatalogSubmissionDtos {
  private CatalogSubmissionDtos() {}

  public record BrandRequest(
    @NotNull UUID sellerId,
    @NotBlank @Size(max = 160) String name,
    @NotBlank @Size(max = 180) String slug,
    @Size(max = 4000) String description
  ) {}

  public record CategoryRequest(
    @NotNull UUID sellerId,
    UUID parentCategoryId,
    @NotBlank @Size(max = 160) String name,
    @NotBlank @Size(max = 180) String slug,
    @Size(max = 4000) String description,
    Integer displayOrder
  ) {}
}
