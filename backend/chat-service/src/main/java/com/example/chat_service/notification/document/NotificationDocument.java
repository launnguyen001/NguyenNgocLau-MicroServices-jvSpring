package com.example.chat_service.notification.document;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("notifications")
@CompoundIndex(name="ux_notification_event_recipient",def="{'eventId':1,'recipientId':1}",unique=true)
@CompoundIndex(name="ix_notification_recipient_created",def="{'recipientId':1,'createdAt':-1}")
@CompoundIndex(name="ix_notification_recipient_unread",def="{'recipientId':1,'isRead':1,'createdAt':-1}")
public class NotificationDocument {
  @Id private String id; private String eventId; private String recipientId; private String type;
  private String title; private String message; private String referenceType; private String referenceId;
  private boolean isRead; private Instant createdAt; private Instant readAt;
  public NotificationDocument(){}
  public String getId(){return id;} public void setId(String v){id=v;}
  public String getEventId(){return eventId;} public void setEventId(String v){eventId=v;}
  public String getRecipientId(){return recipientId;} public void setRecipientId(String v){recipientId=v;}
  public String getType(){return type;} public void setType(String v){type=v;}
  public String getTitle(){return title;} public void setTitle(String v){title=v;}
  public String getMessage(){return message;} public void setMessage(String v){message=v;}
  public String getReferenceType(){return referenceType;} public void setReferenceType(String v){referenceType=v;}
  public String getReferenceId(){return referenceId;} public void setReferenceId(String v){referenceId=v;}
  public boolean isRead(){return isRead;} public void setRead(boolean v){isRead=v;}
  public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
  public Instant getReadAt(){return readAt;} public void setReadAt(Instant v){readAt=v;}
}