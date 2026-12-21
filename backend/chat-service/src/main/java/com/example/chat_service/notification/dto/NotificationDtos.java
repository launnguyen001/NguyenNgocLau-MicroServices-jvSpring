package com.example.chat_service.notification.dto;

import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class NotificationDtos {
  private NotificationDtos(){}
  public record Response(String id,String type,String title,String message,String referenceType,String referenceId,boolean isRead,Instant createdAt,Instant readAt){}
  public record UnreadCountResponse(long count){}
  public record PreferenceRequest(Boolean inAppEnabled,Boolean emailEnabled,@Size(max=100) List<String> mutedTypes){}
  public record PreferenceResponse(boolean inAppEnabled,boolean emailEnabled,List<String> mutedTypes){}
}
