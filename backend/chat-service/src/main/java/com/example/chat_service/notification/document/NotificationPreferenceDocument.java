package com.example.chat_service.notification.document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("notification_preferences")
public class NotificationPreferenceDocument {
  @Id private String id;
  @Indexed(unique=true) private String userId;
  private boolean inAppEnabled=true;
  private boolean emailEnabled=true;
  private List<String> mutedTypes=new ArrayList<>();
  private Instant updatedAt;
  public NotificationPreferenceDocument(){}
  public String getId(){return id;} public void setId(String v){id=v;}
  public String getUserId(){return userId;} public void setUserId(String v){userId=v;}
  public boolean isInAppEnabled(){return inAppEnabled;} public void setInAppEnabled(boolean v){inAppEnabled=v;}
  public boolean isEmailEnabled(){return emailEnabled;} public void setEmailEnabled(boolean v){emailEnabled=v;}
  public List<String> getMutedTypes(){return mutedTypes;} public void setMutedTypes(List<String> v){mutedTypes=v;}
  public Instant getUpdatedAt(){return updatedAt;} public void setUpdatedAt(Instant v){updatedAt=v;}
}