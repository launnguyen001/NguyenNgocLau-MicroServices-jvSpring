package com.example.chat_service.notification.controller;

import com.example.chat_service.notification.dto.NotificationDtos;
import com.example.chat_service.notification.service.NotificationService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
  private final NotificationService service;

  public NotificationController(NotificationService service) {
    this.service = service;
  }

  @GetMapping
  public List<NotificationDtos.Response> list(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.list(userId(jwt), page, size);
  }

  @GetMapping("/unread-count")
  public NotificationDtos.UnreadCountResponse unreadCount(@AuthenticationPrincipal Jwt jwt) {
    return service.unreadCount(userId(jwt));
  }

  @PatchMapping("/{id}/read")
  public void read(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
    service.markRead(userId(jwt), id);
  }

  @PatchMapping("/read-all")
  public void readAll(@AuthenticationPrincipal Jwt jwt) {
    service.markAllRead(userId(jwt));
  }

  @GetMapping("/preferences")
  public NotificationDtos.PreferenceResponse preferences(@AuthenticationPrincipal Jwt jwt) {
    return service.getPreferences(userId(jwt));
  }

  @PatchMapping("/preferences")
  public NotificationDtos.PreferenceResponse updatePreferences(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NotificationDtos.PreferenceRequest request) {
    return service.updatePreferences(userId(jwt), request);
  }

  private UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
