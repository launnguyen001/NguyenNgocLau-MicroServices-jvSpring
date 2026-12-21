package com.example.product_services.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class ProductDtos {

  private ProductDtos() {}

  public record CreateRequest(
    @NotNull UUID brandId,
    @NotNull UUID categoryId,
    @NotBlank @Size(max = 240) String name,
    @NotBlank @Size(max = 260) String slug,
    String description
  ) {}

  public record SubmissionRequest(
    @NotNull UUID sellerId,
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
    boolean active,
    UUID submittedBySellerId,
    String rejectionReason,
    Instant createdAt,
    Instant updatedAt
  ) {}

  public record ApprovalRequest(
    @NotBlank @Pattern(regexp = "DRAFT|PENDING_REVIEW|APPROVED|REJECTED|SUSPENDED") String approvalStatus,
    @Size(max = 2000) String rejectionReason
  ) {}

  public record ActiveRequest(boolean active) {}
}
