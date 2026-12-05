package com.example.product_services.service;

import com.example.product_services.client.UserServiceClient;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class SellerOwnershipGuard {

  private final UserServiceClient userServiceClient;

  public SellerOwnershipGuard(UserServiceClient userServiceClient) {
    this.userServiceClient = userServiceClient;
  }

  public void requireActiveMembership(UUID sellerId) {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
      throw new ResponseStatusException(
        HttpStatus.UNAUTHORIZED,
        "Authenticated user is required"
      );
    }
    boolean administrator = authentication
      .getAuthorities()
      .stream()
      .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    if (administrator) {
      return;
    }
    UUID userId = UUID.fromString(jwtAuthentication.getToken().getSubject());
    if (!userServiceClient.isActiveSellerMember(sellerId, userId)) {
      throw new ResponseStatusException(
        HttpStatus.FORBIDDEN,
        "The authenticated user is not an active member of this seller"
      );
    }
  }
}
