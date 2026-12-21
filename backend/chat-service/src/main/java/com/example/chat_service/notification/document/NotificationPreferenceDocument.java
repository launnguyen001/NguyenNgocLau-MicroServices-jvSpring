package com.example.chat_service.notification.document;

import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("notification_preferences")
public class NotificationPreferenceDocument {
  @Id
  private String id;

  @Indexed(unique = true)
  private String userId;

  private boolean inAppEnabled = true;
  private boolean emailEnabled = false;
  private List<String> mutedTypes;
  private Instant updatedAt;

  public NotificationPreferenceDocument() {}

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public String getUserId() {
    return userId;
  }

  public void setUserId(String userId) {
    this.userId = userId;
  }

  public boolean isInAppEnabled() {
    return inAppEnabled;
  }

  public void setInAppEnabled(boolean inAppEnabled) {
    this.inAppEnabled = inAppEnabled;
  }

  public boolean isEmailEnabled() {
    return emailEnabled;
  }

  public void setEmailEnabled(boolean emailEnabled) {
    this.emailEnabled = emailEnabled;
  }

  public List<String> getMutedTypes() {
    return mutedTypes;
  }

  public void setMutedTypes(List<String> mutedTypes) {
    this.mutedTypes = mutedTypes;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(Instant updatedAt) {
    this.updatedAt = updatedAt;
  }
}
