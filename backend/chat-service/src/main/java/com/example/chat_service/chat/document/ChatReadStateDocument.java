package com.example.chat_service.chat.document;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("chat_read_states")
@CompoundIndex(name = "ux_chat_read_state_room_user", def = "{'roomId':1,'userId':1}", unique = true)
public class ChatReadStateDocument {
  @Id
  private String id;
  private String roomId;
  private String userId;
  private String lastReadMessageId;
  private Instant readAt;

  public ChatReadStateDocument() {}

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public String getRoomId() {
    return roomId;
  }

  public void setRoomId(String roomId) {
    this.roomId = roomId;
  }

  public String getUserId() {
    return userId;
  }

  public void setUserId(String userId) {
    this.userId = userId;
  }

  public String getLastReadMessageId() {
    return lastReadMessageId;
  }

  public void setLastReadMessageId(String lastReadMessageId) {
    this.lastReadMessageId = lastReadMessageId;
  }

  public Instant getReadAt() {
    return readAt;
  }

  public void setReadAt(Instant readAt) {
    this.readAt = readAt;
  }
}
