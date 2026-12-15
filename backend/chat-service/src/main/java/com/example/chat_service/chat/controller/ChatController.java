package com.example.chat_service.chat.controller;

import com.example.chat_service.chat.dto.ChatDtos;
import com.example.chat_service.chat.service.ChatPresenceTracker;
import com.example.chat_service.chat.service.ChatService;
import com.example.chat_service.client.UserDirectoryClient;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/chat")
public class ChatController {
  private final ChatService chat;
  private final ChatPresenceTracker presence;

  public ChatController(ChatService chat, ChatPresenceTracker presence) {
    this.chat = chat;
    this.presence = presence;
  }

  @GetMapping({"/users", "/users/search"})
  public List<UserDirectoryClient.UserSnapshot> searchUsers(
      @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "20") int limit) {
    return chat.searchUsers(q, limit);
  }

  @PostMapping("/conversations/direct")
  public ChatDtos.ConversationResponse direct(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChatDtos.DirectConversationRequest request) {
    return chat.createDirect(userId(jwt), request.participantId());
  }

  @PostMapping("/conversations/group")
  public ChatDtos.ConversationResponse group(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChatDtos.GroupConversationRequest request) {
    return chat.createGroup(userId(jwt), request);
  }

  @GetMapping("/conversations")
  public List<ChatDtos.ConversationResponse> conversations(@AuthenticationPrincipal Jwt jwt) {
    return chat.listConversations(userId(jwt));
  }

  @GetMapping("/conversations/{roomId}/messages")
  public List<ChatDtos.MessageResponse> messages(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String roomId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return chat.listMessages(userId(jwt), roomId, page, size);
  }

  @PostMapping("/conversations/{roomId}/messages")
  public ChatDtos.MessageResponse send(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String roomId,
      @Valid @RequestBody ChatDtos.SendMessageRequest request) {
    return chat.sendMessage(userId(jwt), roomId, request.content());
  }

  @PatchMapping("/conversations/{roomId}/read")
  public void read(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String roomId,
      @RequestBody Map<String, String> body) {
    chat.markRead(userId(jwt), roomId, body.get("lastMessageId"));
  }

  @GetMapping("/presence/{userId}")
  public ChatDtos.PresenceResponse presence(@PathVariable String userId) {
    return new ChatDtos.PresenceResponse(userId, presence.isOnline(userId), presence.lastSeen(userId));
  }

  private UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
