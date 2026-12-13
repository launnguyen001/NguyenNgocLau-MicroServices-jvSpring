package com.example.product_services.client;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class UserServiceClient {

  private final RestClient restClient;

  public UserServiceClient(
    RestClient.Builder builder,
    @Value("${services.user-service.base-url}") String baseUrl
  ) {
    this.restClient = builder.baseUrl(baseUrl).build();
  }

  public SellerSnapshot getSeller(UUID sellerId) {
    return withCallerToken(() ->
      restClient
        .get()
        .uri("/api/v1/sellers/{sellerId}", sellerId)
        .headers(headers -> headers.setBearerAuth(currentToken()))
        .retrieve()
        .body(SellerSnapshot.class)
    );
  }

  public boolean isActiveSellerMember(UUID sellerId, UUID userId) {
    Boolean result = withCallerToken(() ->
      restClient
        .get()
        .uri(
          "/api/v1/sellers/{sellerId}/members/{userId}/active",
          sellerId,
          userId
        )
        .headers(headers -> headers.setBearerAuth(currentToken()))
        .retrieve()
        .body(Boolean.class)
    );
    return Boolean.TRUE.equals(result);
  }

  public boolean hasSellerPermission(UUID sellerId, UUID userId, String permissionCode) {
    Boolean allowed = withCallerToken(() -> restClient.get()
      .uri("/api/v1/sellers/{sellerId}/members/{userId}/permissions/{permissionCode}",
        sellerId, userId, permissionCode)
      .headers(headers -> headers.setBearerAuth(currentToken()))
      .retrieve().body(Boolean.class));
    return Boolean.TRUE.equals(allowed);
  }

  /**
   * Resolve a seller address with the caller's own token so User Service can
   * enforce membership/ownership. Used when a seller or admin assigns a
   * warehouse to a SKU.
   */
  public SellerAddressSnapshot getSellerAddress(UUID sellerId, UUID addressId) {
    String token = currentToken();
    try {
      return restClient
        .get()
        .uri("/api/v1/sellers/{sellerId}/addresses/{addressId}", sellerId, addressId)
        .headers(headers -> headers.setBearerAuth(token))
        .retrieve()
        .body(SellerAddressSnapshot.class);
    } catch (RestClientResponseException ex) {
      throw new ResponseStatusException(
        HttpStatus.BAD_REQUEST,
        "Warehouse address is invalid for this seller."
      );
    } catch (RestClientException ex) {
      throw new ResponseStatusException(
        HttpStatus.SERVICE_UNAVAILABLE,
        "User Service is unavailable or could not verify the warehouse address.",
        ex
      );
    }
  }

  private String currentToken() {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
      return jwtAuthentication.getToken().getTokenValue();
    }
    throw new ResponseStatusException(
      HttpStatus.UNAUTHORIZED,
      "A valid user access token is required."
    );
  }

  private <T> T withCallerToken(java.util.function.Supplier<T> request) {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
      throw new ResponseStatusException(
        HttpStatus.UNAUTHORIZED,
        "A valid user access token is required for User Service calls."
      );
    }
    try {
      return request.get();
    } catch (RestClientException ex) {
      throw new ResponseStatusException(
        HttpStatus.SERVICE_UNAVAILABLE,
        "User Service is unavailable or could not verify the request.",
        ex
      );
    }
  }

  public record SellerSnapshot(
    UUID id,
    String slug,
    String displayName,
    String legalName,
    String accountStatus,
    String verificationStatus
  ) {}

  public record SellerAddressSnapshot(
    UUID id,
    UUID sellerId,
    String addressType,
    String countryCode,
    String postalCode,
    String region,
    String city,
    String district,
    String ward,
    String addressLine1,
    String addressLine2
  ) {}
}
