package com.example.shipping_service.client;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class UserServiceMembershipClient {
  private final RestClient user;
  public UserServiceMembershipClient(RestClient.Builder builder,
      @Value("\${services.user-service.base-url}") String baseUrl) {
    this.user = builder.clone().baseUrl(baseUrl).build();
  }

  public boolean hasPermission(UUID sellerId, UUID userId, String permission) {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken jwt))
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user token is required.");
    try {
      Boolean allowed = user.get()
        .uri("/api/v1/sellers/{sellerId}/members/{userId}/permissions/{permission}",
          sellerId, userId, permission)
        .headers(headers -> headers.setBearerAuth(jwt.getToken().getTokenValue()))
        .retrieve().body(Boolean.class);
      return Boolean.TRUE.equals(allowed);
    } catch (RestClientResponseException ex) {
      if (ex.getStatusCode().value() == 403 || ex.getStatusCode().value() == 404) return false;
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
        "User Service could not verify seller permissions.", ex);
    }
  }
}
