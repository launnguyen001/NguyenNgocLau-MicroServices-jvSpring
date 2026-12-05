package com.example.product_services.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class SkuSpecificationDtos {
  private SkuSpecificationDtos() {}

  public record UpsertRequest(
      @NotEmpty Map<String, Object> attributes,
      @Size(max = 32) String schemaVersion) {}

  public record Response(
      UUID skuId,
      Map<String, Object> attributes,
      String schemaVersion,
      Instant createdAt,
      Instant updatedAt) {}
}
