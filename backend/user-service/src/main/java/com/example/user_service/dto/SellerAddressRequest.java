package com.example.user_service.dto;

import com.example.user_service.enums.SellerAddressType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;

public record SellerAddressRequest(
  @NotNull SellerAddressType addressType,
  @NotBlank @Size(max = 160) String contactName,
  @NotBlank @Pattern(regexp = "^\\+[1-9][0-9]{7,14}$") String contactPhoneE164,
  @NotBlank @Pattern(regexp = "^[A-Z]{2}$") String countryCode,
  @Size(max = 20) String postalCode,
  @Size(max = 120) String region,
  @NotBlank @Size(max = 120) String city,
  @Size(max = 120) String district,
  @Size(max = 120) String ward,
  @NotBlank @Size(max = 255) String addressLine1,
  @Size(max = 255) String addressLine2,
  @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
  @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
  Boolean defaultAddress
) {}
