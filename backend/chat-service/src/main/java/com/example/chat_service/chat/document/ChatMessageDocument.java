package com.example.chat_service.chat.document;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("chat_messages")
public class ChatMessageDocument {
  @Id private String id; private String roomId; private String senderId; private String content;
  private Instant createdAt; private Instant editedAt; private Instant deletedAt;
  public ChatMessageDocument(){}
  public String getId(){return id;} public void setId(String v){id=v;}
  public String getRoomId(){return roomId;} public void setRoomId(String v){roomId=v;}
  public String getSenderId(){return senderId;} public void setSenderId(String v){senderId=v;}
  public String getContent(){return content;} public void setContent(String v){content=v;}
  public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
  public Instant getEditedAt(){return editedAt;} public void setEditedAt(Instant v){editedAt=v;}
  public Instant getDeletedAt(){return deletedAt;} public void setDeletedAt(Instant v){deletedAt=v;}
}