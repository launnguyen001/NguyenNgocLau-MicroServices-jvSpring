package com.example.chat_service.notification.document;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("notifications")
@CompoundIndex(name = "ux_notification_event_recipient", def = "{'eventId':1,'recipientId':1}", unique = true)
@CompoundIndex(name = "ix_notification_recipient_created", def = "{'recipientId':1,'createdAt':-1}")
@CompoundIndex(name = "ix_notification_recipient_unread", def = "{'recipientId':1,'isRead':1,'createdAt':-1}")
public class NotificationDocument {
  @Id
  private String id;
  private String eventId;
  private String recipientId;
  private String type;
  private String title;
  private String message;
  private String referenceType;
  private String referenceId;
  private boolean isRead;
  private Instant createdAt;
  private Instant readAt;

  public NotificationDocument() {}

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public String getEventId() {
    return eventId;
  }

  public void setEventId(String eventId) {
    this.eventId = eventId;
  }

  public String getRecipientId() {
    return recipientId;
  }

  public void setRecipientId(String recipientId) {
    this.recipientId = recipientId;
  }

  public String getType() {
    return type;
  }

  public void setType(String type) {
    this.type = type;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getMessage() {
    return message;
  }

  public void setMessage(String message) {
    this.message = message;
  }

  public String getReferenceType() {
    return referenceType;
  }

  public void setReferenceType(String referenceType) {
    this.referenceType = referenceType;
  }

  public String getReferenceId() {
    return referenceId;
  }

  public void setReferenceId(String referenceId) {
    this.referenceId = referenceId;
  }

  public boolean isRead() {
    return isRead;
  }

  public void setRead(boolean read) {
    this.isRead = read;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(Instant createdAt) {
    this.createdAt = createdAt;
  }

  public Instant getReadAt() {
    return readAt;
  }

  public void setReadAt(Instant readAt) {
    this.readAt = readAt;
  }
}
