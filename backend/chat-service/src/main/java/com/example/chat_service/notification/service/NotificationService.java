package com.example.chat_service.notification.service;

import com.example.chat_service.notification.document.NotificationDocument;
import com.example.chat_service.notification.document.NotificationPreferenceDocument;
import com.example.chat_service.notification.dto.NotificationDtos;
import com.example.chat_service.notification.repository.NotificationPreferenceRepository;
import com.example.chat_service.notification.repository.NotificationRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {
  private final NotificationRepository notifications;
  private final NotificationPreferenceRepository preferences;

  public NotificationService(
      NotificationRepository notifications, NotificationPreferenceRepository preferences) {
    this.notifications = notifications;
    this.preferences = preferences;
  }

  public List<NotificationDtos.Response> list(UUID userId, int page, int size) {
    int safePage = Math.max(0, page);
    int safeSize = Math.max(1, Math.min(size, 100));
    PageRequest pageRequest = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

    return notifications.findByRecipientIdOrderByCreatedAtDesc(userId.toString(), pageRequest).stream()
        .map(this::toResponse)
        .toList();
  }

  public NotificationDtos.UnreadCountResponse unreadCount(UUID userId) {
    return new NotificationDtos.UnreadCountResponse(
        notifications.countByRecipientIdAndIsReadFalse(userId.toString()));
  }

  public void markRead(UUID userId, String id) {
    notifications
        .findByIdAndRecipientId(id, userId.toString())
        .ifPresent(
            notification -> {
              if (!notification.isRead()) {
                notification.setRead(true);
                notification.setReadAt(Instant.now());
                notifications.save(notification);
              }
            });
  }

  public void markAllRead(UUID userId) {
    List<NotificationDocument> unread =
        notifications.findByRecipientIdAndIsReadFalseOrderByCreatedAtDesc(userId.toString());
    if (unread.isEmpty()) {
      return;
    }

    Instant now = Instant.now();
    unread.forEach(
        notification -> {
          notification.setRead(true);
          notification.setReadAt(now);
        });
    notifications.saveAll(unread);
  }

  public NotificationDtos.PreferenceResponse getPreferences(UUID userId) {
    return toPreferenceResponse(preference(userId));
  }

  public NotificationDtos.PreferenceResponse updatePreferences(
      UUID userId, NotificationDtos.PreferenceRequest request) {
    NotificationPreferenceDocument preference = preference(userId);
    if (request.inAppEnabled() != null) {
      preference.setInAppEnabled(request.inAppEnabled());
    }
    if (request.emailEnabled() != null) {
      preference.setEmailEnabled(request.emailEnabled());
    }
    if (request.mutedTypes() != null) {
      preference.setMutedTypes(request.mutedTypes());
    }
    preference.setUpdatedAt(Instant.now());
    return toPreferenceResponse(preferences.save(preference));
  }

  private NotificationPreferenceDocument preference(UUID userId) {
    return preferences
        .findByUserId(userId.toString())
        .orElseGet(
            () -> {
              NotificationPreferenceDocument preference = new NotificationPreferenceDocument();
              preference.setId(UUID.randomUUID().toString());
              preference.setUserId(userId.toString());
              preference.setInAppEnabled(true);
              preference.setEmailEnabled(false);
              preference.setMutedTypes(List.of());
              preference.setUpdatedAt(Instant.now());
              return preferences.save(preference);
            });
  }

  private NotificationDtos.Response toResponse(NotificationDocument notification) {
    return new NotificationDtos.Response(
        notification.getId(),
        notification.getType(),
        notification.getTitle(),
        notification.getMessage(),
        notification.getReferenceType(),
        notification.getReferenceId(),
        notification.isRead(),
        notification.getCreatedAt(),
        notification.getReadAt());
  }

  private NotificationDtos.PreferenceResponse toPreferenceResponse(NotificationPreferenceDocument preference) {
    return new NotificationDtos.PreferenceResponse(
        preference.isInAppEnabled(), preference.isEmailEnabled(), preference.getMutedTypes());
  }
}
