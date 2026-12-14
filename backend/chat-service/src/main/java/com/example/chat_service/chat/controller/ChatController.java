package com.example.chat_service.chat.controller;

import com.example.chat_service.chat.dto.ChatDtos;
import com.example.chat_service.chat.service.ChatService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/chat")
public class ChatController {
  private final ChatService chat;
  private final com.example.chat_service.chat.service.ChatPresenceTracker presence;
  public ChatController(ChatService chat,com.example.chat_service.chat.service.ChatPresenceTracker presence){this.chat=chat;this.presence=presence;}
  @PostMapping("/conversations/direct") @ResponseStatus(HttpStatus.CREATED)
  public ChatDtos.ConversationResponse direct(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody ChatDtos.DirectConversationRequest r){return chat.createDirect(actor(jwt),r.participantId());}
  @PostMapping("/conversations/group") @ResponseStatus(HttpStatus.CREATED)
  public ChatDtos.ConversationResponse group(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody ChatDtos.GroupConversationRequest r){return chat.createGroup(actor(jwt),r);}
  @GetMapping("/users")
  public List<com.example.chat_service.client.UserDirectoryClient.UserSnapshot> searchUsers(@RequestParam String q,@RequestParam(defaultValue="20") int limit){return chat.searchUsers(q,limit);}
  @GetMapping("/presence/{userId}")
  public java.util.Map<String,Boolean> presence(@PathVariable UUID userId){return java.util.Map.of("online",presence.isOnline(userId));}
  @GetMapping("/conversations")
  public List<ChatDtos.ConversationResponse> conversations(@AuthenticationPrincipal Jwt jwt){return chat.listConversations(actor(jwt));}
  @GetMapping("/conversations/{roomId}/messages")
  public List<ChatDtos.MessageResponse> messages(@AuthenticationPrincipal Jwt jwt,@PathVariable String roomId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="50") int size){return chat.listMessages(actor(jwt),roomId,page,size);}
  @PostMapping("/conversations/{roomId}/messages") @ResponseStatus(HttpStatus.CREATED)
  public ChatDtos.MessageResponse send(@AuthenticationPrincipal Jwt jwt,@PathVariable String roomId,@Valid @RequestBody ChatDtos.SendMessageRequest r){return chat.sendMessage(actor(jwt),roomId,r.content());}
  @PatchMapping("/conversations/{roomId}/read") @ResponseStatus(HttpStatus.NO_CONTENT)
  public void read(@AuthenticationPrincipal Jwt jwt,@PathVariable String roomId,@RequestBody(required=false) ChatDtos.ReadRequest r){chat.markRead(actor(jwt),roomId,r==null?null:r.lastReadMessageId());}
  private UUID actor(Jwt jwt){return UUID.fromString(jwt.getSubject());}
}