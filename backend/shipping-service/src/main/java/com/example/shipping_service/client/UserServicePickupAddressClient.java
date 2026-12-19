package com.example.shipping_service.client;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

/** Retrieves private seller pickup contacts only through the trusted service API. */
@Component
public class UserServicePickupAddressClient {
  private final RestClient user;
  private final String internalToken;

  public UserServicePickupAddressClient(RestClient.Builder builder,
      @Value("${services.user-service.base-url}") String baseUrl,
      @Value("${services.internal.token:}") String internalToken) {
    this.user = builder.clone().baseUrl(baseUrl).build();
    this.internalToken = internalToken;
  }

  public PickupAddress get(UUID sellerId, UUID addressId) {
    if (internalToken == null || internalToken.isBlank()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
          "INTERNAL_SERVICE_TOKEN is required for private seller pickup details.");
    }
    try {
      return user.get()
        .uri("/api/v1/internal/sellers/{sellerId}/pickup-addresses/{addressId}", sellerId, addressId)
        .header("X-Internal-Service-Token", internalToken)
        .retrieve().body(PickupAddress.class);
    } catch (RestClientResponseException ex) {
      HttpStatus status = ex.getStatusCode().value() == 404 ? HttpStatus.UNPROCESSABLE_CONTENT
          : ex.getStatusCode().value() == 401 ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY;
      throw new ResponseStatusException(status, "User Service could not provide the selected seller pickup address.", ex);
    } catch (RestClientException ex) {
      throw new IllegalStateException("User Service is temporarily unavailable while reading seller pickup details.", ex);
    }
  }

  public record PickupAddress(UUID id, UUID sellerId, String contactName, String contactPhoneE164,
    String countryCode, String postalCode, String region, String city, String district, String ward,
    String addressLine1, String addressLine2) {}
}
