package com.example.product_services.service;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class ReviewOwnershipGuard {

  public void requireOwnerOrModerator(UUID customerId) {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
      throw new ResponseStatusException(
        HttpStatus.UNAUTHORIZED,
        "Authenticated user is required"
      );
    }
    boolean moderator = authentication
      .getAuthorities()
      .stream()
      .anyMatch(authority -> "review:moderate".equals(authority.getAuthority())
      );
    UUID callerId = UUID.fromString(jwtAuthentication.getToken().getSubject());
    if (!moderator && !callerId.equals(customerId)) {
      throw new ResponseStatusException(
        HttpStatus.FORBIDDEN,
        "A user can only manage their own review"
      );
    }
  }

  public void requireCurrentUser(UUID customerId) {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
      throw new ResponseStatusException(
        HttpStatus.UNAUTHORIZED,
        "Authenticated user is required"
      );
    }
    UUID callerId = UUID.fromString(jwtAuthentication.getToken().getSubject());
    if (!callerId.equals(customerId)) {
      throw new ResponseStatusException(
        HttpStatus.FORBIDDEN,
        "Review customerId must match the authenticated user"
      );
    }
  }
}
