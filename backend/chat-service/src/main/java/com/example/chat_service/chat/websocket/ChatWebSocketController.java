package com.example.chat_service.chat.websocket;

import com.example.chat_service.chat.dto.ChatDtos;
import com.example.chat_service.chat.service.ChatService;
import java.security.Principal;
import java.util.UUID;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

@Controller
public class ChatWebSocketController {
  private final ChatService chat;
  public ChatWebSocketController(ChatService chat){this.chat=chat;}
  @MessageMapping("/chat/{roomId}/send")
  public void send(@DestinationVariable String roomId,ChatDtos.SendMessageRequest request,Principal principal){
    chat.sendMessage(UUID.fromString(principal.getName()),roomId,request.content());
  }
  @MessageMapping("/chat/{roomId}/typing")
  public void typing(@DestinationVariable String roomId,TypingRequest request,Principal principal){
    chat.typing(UUID.fromString(principal.getName()),roomId,request.typing());
  }
  public record TypingRequest(boolean typing){}
}
