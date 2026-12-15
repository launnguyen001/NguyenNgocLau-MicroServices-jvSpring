package com.example.chat_service.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ChatDtos {
  private ChatDtos(){}
  public record DirectConversationRequest(@NotNull UUID participantId){}
  public record GroupConversationRequest(@NotBlank @Size(max=120) String name,@NotNull @Size(min=2,max=30) List<UUID> participantIds){}
  public record SendMessageRequest(@NotBlank @Size(max=5000) String content){}
  public record ReadRequest(String lastReadMessageId){}
  public record ParticipantResponse(UUID userId,String displayName,String avatarUrl){}
  public record ConversationResponse(String id,String roomType,String name,List<ParticipantResponse> participants,String lastMessagePreview,Instant lastMessageAt,long unreadCount,Instant createdAt,Instant updatedAt){}
  public record MessageResponse(String id,String roomId,String senderId,String content,Instant createdAt,Instant editedAt,Instant deletedAt){}
  public record ChatRealtimeEvent(String type,String roomId,MessageResponse message,String actorId,Instant occurredAt){}
  public record PresenceResponse(String userId,boolean online,Instant lastSeenAt){}
}
