package com.example.chat_service.notification.controller;

import com.example.chat_service.notification.dto.NotificationDtos;
import com.example.chat_service.notification.service.NotificationService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
  private final NotificationService service;
  public NotificationController(NotificationService service){this.service=service;}

  @GetMapping
  public List<NotificationDtos.Response> list(@AuthenticationPrincipal Jwt jwt,
      @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){
    return service.list(actor(jwt),page,size);
  }
  @GetMapping("/unread-count")
  public NotificationDtos.UnreadCount unread(@AuthenticationPrincipal Jwt jwt){return service.unreadCount(actor(jwt));}
  @PatchMapping("/{id}/read")
  public NotificationDtos.Response read(@AuthenticationPrincipal Jwt jwt,@PathVariable String id){return service.markRead(actor(jwt),id);}
  @PatchMapping("/read-all")
  public java.util.Map<String,Long> readAll(@AuthenticationPrincipal Jwt jwt){return java.util.Map.of("updated",service.markAllRead(actor(jwt)));}
  @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@AuthenticationPrincipal Jwt jwt,@PathVariable String id){service.delete(actor(jwt),id);}
  @GetMapping("/preferences")
  public NotificationDtos.PreferenceResponse preferences(@AuthenticationPrincipal Jwt jwt){return service.getPreferences(actor(jwt));}
  @PutMapping("/preferences")
  public NotificationDtos.PreferenceResponse updatePreferences(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody NotificationDtos.PreferenceRequest request){return service.updatePreferences(actor(jwt),request);}
  private UUID actor(Jwt jwt){return UUID.fromString(jwt.getSubject());}
}
