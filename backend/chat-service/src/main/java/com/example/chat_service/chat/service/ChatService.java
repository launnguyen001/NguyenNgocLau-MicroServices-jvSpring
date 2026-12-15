package com.example.chat_service.chat.service;

import com.example.chat_service.chat.document.ChatMessageDocument;
import com.example.chat_service.chat.document.ChatReadStateDocument;
import com.example.chat_service.chat.document.ChatRoomDocument;
import com.example.chat_service.chat.dto.ChatDtos;
import com.example.chat_service.chat.repository.ChatMessageRepository;
import com.example.chat_service.chat.repository.ChatReadStateRepository;
import com.example.chat_service.chat.repository.ChatRoomRepository;
import com.example.chat_service.client.UserDirectoryClient;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ChatService {
  private final ChatRoomRepository rooms;
  private final ChatMessageRepository messages;
  private final ChatReadStateRepository readStates;
  private final UserDirectoryClient directory;
  private final SimpMessagingTemplate messaging;

  public ChatService(
      ChatRoomRepository rooms,
      ChatMessageRepository messages,
      ChatReadStateRepository readStates,
      UserDirectoryClient directory,
      SimpMessagingTemplate messaging) {
    this.rooms = rooms;
    this.messages = messages;
    this.readStates = readStates;
    this.directory = directory;
    this.messaging = messaging;
  }

  public ChatDtos.ConversationResponse createDirect(UUID actor, UUID peer) {
    if (actor.equals(peer)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot chat with yourself.");
    }
    if (directory.getUser(peer) == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Chat participant is not active.");
    }

    List<String> participantIds = new ArrayList<>(List.of(actor.toString(), peer.toString()));
    Collections.sort(participantIds);
    String key = String.join(":", participantIds);

    ChatRoomDocument room =
        rooms
            .findByConversationKey(key)
            .orElseGet(
                () -> {
                  ChatRoomDocument newRoom = new ChatRoomDocument();
                  newRoom.setId(UUID.randomUUID().toString());
                  newRoom.setConversationKey(key);
                  newRoom.setRoomType("DIRECT");
                  newRoom.setParticipantIds(participantIds);
                  newRoom.setCreatedBy(actor.toString());
                  newRoom.setCreatedAt(Instant.now());
                  newRoom.setUpdatedAt(Instant.now());
                  try {
                    return rooms.save(newRoom);
                  } catch (DuplicateKeyException ex) {
                    return rooms.findByConversationKey(key).orElseThrow(() -> ex);
                  }
                });

    return response(room, actor.toString());
  }

  public ChatDtos.ConversationResponse createGroup(UUID actor, ChatDtos.GroupConversationRequest request) {
    Set<String> participantIds = new LinkedHashSet<>();
    participantIds.add(actor.toString());
    request.participantIds().forEach(participantId -> participantIds.add(participantId.toString()));

    if (participantIds.size() < 3) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Group chat requires at least three participants.");
    }

    for (String participantId : participantIds) {
      if (!participantId.equals(actor.toString())
          && directory.getUser(UUID.fromString(participantId)) == null) {
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "A group participant is not active.");
      }
    }

    ChatRoomDocument room = new ChatRoomDocument();
    room.setId(UUID.randomUUID().toString());
    room.setConversationKey("GROUP:" + room.getId());
    room.setRoomType("GROUP");
    room.setName(request.name().trim());
    room.setParticipantIds(new ArrayList<>(participantIds));
    room.setCreatedBy(actor.toString());
    room.setCreatedAt(Instant.now());
    room.setUpdatedAt(Instant.now());
    return response(rooms.save(room), actor.toString());
  }

  public List<UserDirectoryClient.UserSnapshot> searchUsers(String query, int limit) {
    return directory.search(query, limit);
  }

  public List<ChatDtos.ConversationResponse> listConversations(UUID actor) {
    return rooms.findByParticipantIdsContainingOrderByUpdatedAtDesc(actor.toString()).stream()
        .map(room -> response(room, actor.toString()))
        .toList();
  }

  public List<ChatDtos.MessageResponse> listMessages(UUID actor, String roomId, int page, int size) {
    requireMember(roomId, actor.toString());
    int safePage = Math.max(0, page);
    int safeSize = Math.max(1, Math.min(size, 100));
    PageRequest pageRequest = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

    return messages.findByRoomIdOrderByCreatedAtDesc(roomId, pageRequest).stream()
        .map(this::messageResponse)
        .toList();
  }

  public ChatDtos.MessageResponse sendMessage(UUID actor, String roomId, String content) {
    ChatRoomDocument room = requireMember(roomId, actor.toString());
    String cleanContent = content == null ? "" : content.trim();
    if (cleanContent.isBlank() || cleanContent.length() > 5000) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Message must contain 1-5000 characters.");
    }

    Instant now = Instant.now();
    ChatMessageDocument message = new ChatMessageDocument();
    message.setId(UUID.randomUUID().toString());
    message.setRoomId(roomId);
    message.setSenderId(actor.toString());
    message.setContent(cleanContent);
    message.setCreatedAt(now);
    messages.save(message);

    room.setLastMessagePreview(
        cleanContent.length() > 160 ? cleanContent.substring(0, 160) : cleanContent);
    room.setLastMessageAt(now);
    room.setUpdatedAt(now);
    rooms.save(room);

    ChatDtos.MessageResponse response = messageResponse(message);
    ChatDtos.ChatRealtimeEvent event =
        new ChatDtos.ChatRealtimeEvent("MESSAGE_CREATED", roomId, response, actor.toString(), now);
    room.getParticipantIds().forEach(participantId -> messaging.convertAndSendToUser(participantId, "/queue/chat", event));
    return response;
  }

  public void markRead(UUID actor, String roomId, String lastMessageId) {
    ChatRoomDocument room = requireMember(roomId, actor.toString());
    ChatReadStateDocument state =
        readStates.findByRoomIdAndUserId(roomId, actor.toString()).orElseGet(ChatReadStateDocument::new);
    if (state.getId() == null) {
      state.setId(UUID.randomUUID().toString());
    }

    state.setRoomId(roomId);
    state.setUserId(actor.toString());
    state.setLastReadMessageId(lastMessageId);
    state.setReadAt(Instant.now());
    readStates.save(state);

    ChatDtos.ChatRealtimeEvent event =
        new ChatDtos.ChatRealtimeEvent("READ", roomId, null, actor.toString(), state.getReadAt());
    room.getParticipantIds().stream()
        .filter(participantId -> !participantId.equals(actor.toString()))
        .forEach(participantId -> messaging.convertAndSendToUser(participantId, "/queue/chat", event));
  }

  public void typing(UUID actor, String roomId, boolean typing) {
    ChatRoomDocument room = requireMember(roomId, actor.toString());
    ChatDtos.ChatRealtimeEvent event =
        new ChatDtos.ChatRealtimeEvent(
            typing ? "TYPING" : "STOP_TYPING", roomId, null, actor.toString(), Instant.now());
    room.getParticipantIds().stream()
        .filter(participantId -> !participantId.equals(actor.toString()))
        .forEach(participantId -> messaging.convertAndSendToUser(participantId, "/queue/chat", event));
  }

  private ChatRoomDocument requireMember(String roomId, String userId) {
    ChatRoomDocument room =
        rooms
            .findById(roomId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found."));
    if (!room.getParticipantIds().contains(userId)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not a conversation participant.");
    }
    return room;
  }

  private ChatDtos.ConversationResponse response(ChatRoomDocument room, String userId) {
    ChatReadStateDocument state = readStates.findByRoomIdAndUserId(room.getId(), userId).orElse(null);
    long unread =
        state == null
            ? messages.countByRoomIdAndSenderIdNot(room.getId(), userId)
            : messages.countByRoomIdAndCreatedAtAfterAndSenderIdNot(
                room.getId(), state.getReadAt(), userId);

    List<ChatDtos.ParticipantResponse> participants =
        room.getParticipantIds().stream()
            .map(UUID::fromString)
            .map(this::participantSnapshot)
            .toList();

    return new ChatDtos.ConversationResponse(
        room.getId(),
        room.getRoomType(),
        room.getName(),
        participants,
        room.getLastMessagePreview(),
        room.getLastMessageAt(),
        unread,
        room.getCreatedAt(),
        room.getUpdatedAt());
  }

  private ChatDtos.ParticipantResponse participantSnapshot(UUID participantId) {
    try {
      UserDirectoryClient.UserSnapshot user = directory.getUser(participantId);
      return new ChatDtos.ParticipantResponse(
          participantId,
          user == null ? "Tài khoản không khả dụng" : user.displayName(),
          user == null ? null : user.avatarUrl());
    } catch (ResponseStatusException ex) {
      if (ex.getStatusCode().value() != HttpStatus.SERVICE_UNAVAILABLE.value()) {
        throw ex;
      }
      return new ChatDtos.ParticipantResponse(
          participantId, "User " + participantId.toString().substring(0, 8), null);
    }
  }

  private ChatDtos.MessageResponse messageResponse(ChatMessageDocument message) {
    return new ChatDtos.MessageResponse(
        message.getId(),
        message.getRoomId(),
        message.getSenderId(),
        message.getContent(),
        message.getCreatedAt(),
        message.getEditedAt(),
        message.getDeletedAt());
  }
}
