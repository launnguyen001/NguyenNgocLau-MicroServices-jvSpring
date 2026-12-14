package com.example.chat_service.notification.dto;

import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class NotificationDtos {
  private NotificationDtos(){}
  public record Response(String id,String type,String title,String message,String referenceType,String referenceId,boolean isRead,Instant createdAt,Instant readAt){}
  public record UnreadCount(long count){}
  public record PreferenceRequest(boolean inAppEnabled,boolean emailEnabled,@Size(max=100) List<String> mutedTypes){}
  public record PreferenceResponse(boolean inAppEnabled,boolean emailEnabled,List<String> mutedTypes,Instant updatedAt){}
}