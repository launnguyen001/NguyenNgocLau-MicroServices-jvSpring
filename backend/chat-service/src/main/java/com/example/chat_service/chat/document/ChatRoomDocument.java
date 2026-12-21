package com.example.chat_service.chat.document;

import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("chat_rooms")
@CompoundIndex(name = "ux_chat_room_conversation_key", def = "{'conversationKey':1}", unique = true, sparse = true)
public class ChatRoomDocument {
  @Id
  private String id;
  private String conversationKey;
  private String roomType;
  private String name;
  private List<String> participantIds;
  private String createdBy;
  private String lastMessagePreview;
  private Instant lastMessageAt;
  private Instant createdAt;
  private Instant updatedAt;

  public ChatRoomDocument() {}

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }

  public String getConversationKey() {
    return conversationKey;
  }

  public void setConversationKey(String conversationKey) {
    this.conversationKey = conversationKey;
  }

  public String getRoomType() {
    return roomType;
  }

  public void setRoomType(String roomType) {
    this.roomType = roomType;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public List<String> getParticipantIds() {
    return participantIds;
  }

  public void setParticipantIds(List<String> participantIds) {
    this.participantIds = participantIds;
  }

  public String getCreatedBy() {
    return createdBy;
  }

  public void setCreatedBy(String createdBy) {
    this.createdBy = createdBy;
  }

  public String getLastMessagePreview() {
    return lastMessagePreview;
  }

  public void setLastMessagePreview(String lastMessagePreview) {
    this.lastMessagePreview = lastMessagePreview;
  }

  public Instant getLastMessageAt() {
    return lastMessageAt;
  }

  public void setLastMessageAt(Instant lastMessageAt) {
    this.lastMessageAt = lastMessageAt;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(Instant createdAt) {
    this.createdAt = createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(Instant updatedAt) {
    this.updatedAt = updatedAt;
  }
}
