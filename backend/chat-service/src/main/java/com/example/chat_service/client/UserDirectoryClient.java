package com.example.chat_service.client;

import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class UserDirectoryClient {
  private static final Logger log = LoggerFactory.getLogger(UserDirectoryClient.class);

  private final RestClient rest;
  private final String internalToken;

  public UserDirectoryClient(
      RestClient.Builder builder,
      @Value("${services.user-service.base-url}") String baseUrl,
      @Value("${services.internal.token:}") String internalToken) {
    this.rest = builder.clone().baseUrl(baseUrl).build();
    this.internalToken = internalToken;
  }

  public record UserSnapshot(UUID userId, String displayName, String avatarUrl, String email) {}

  public UserSnapshot getUser(UUID userId) {
    try {
      return rest
          .get()
          .uri("/api/v1/internal/users/{id}/directory", userId)
          .headers(headers -> headers.set("X-Internal-Service-Token", requireToken()))
          .retrieve()
          .body(UserSnapshot.class);
    } catch (RestClientResponseException ex) {
      if (ex.getStatusCode().value() == 404) {
        return null;
      }
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "User directory unavailable.", ex);
    } catch (RestClientException ex) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "User directory unavailable.", ex);
    }
  }

  public List<UserSnapshot> search(String query, int limit) {
    try {
      UserSnapshot[] result =
          rest
              .get()
              .uri(
                  uriBuilder ->
                      uriBuilder
                          .path("/api/v1/internal/users/directory/search")
                          .queryParam("q", query == null ? "" : query)
                          .queryParam("limit", limit)
                          .build())
              .headers(headers -> headers.set("X-Internal-Service-Token", requireToken()))
              .retrieve()
              .body(UserSnapshot[].class);
      return result == null ? List.of() : List.of(result);
    } catch (RestClientException ex) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "User directory unavailable.", ex);
    }
  }

  public List<UserSnapshot> sellerRecipients(UUID sellerId) {
    try {
      UserSnapshot[] result =
          rest
              .get()
              .uri("/api/v1/internal/sellers/{sellerId}/notification-recipients", sellerId)
              .headers(headers -> headers.set("X-Internal-Service-Token", requireToken()))
              .retrieve()
              .body(UserSnapshot[].class);
      return result == null ? List.of() : List.of(result);
    } catch (RestClientException ex) {
      log.warn("Could not load seller notification recipients for {}.", sellerId, ex);
      return List.of();
    }
  }

  public List<UserSnapshot> adminRecipients() {
    try {
      UserSnapshot[] result =
          rest
              .get()
              .uri("/api/v1/internal/admins/notification-recipients")
              .headers(headers -> headers.set("X-Internal-Service-Token", requireToken()))
              .retrieve()
              .body(UserSnapshot[].class);
      return result == null ? List.of() : List.of(result);
    } catch (RestClientException ex) {
      log.warn("Could not load admin notification recipients.", ex);
      return List.of();
    }
  }

  private String requireToken() {
    if (internalToken == null || internalToken.isBlank()) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "Chat internal token is not configured.");
    }
    return internalToken;
  }
}
