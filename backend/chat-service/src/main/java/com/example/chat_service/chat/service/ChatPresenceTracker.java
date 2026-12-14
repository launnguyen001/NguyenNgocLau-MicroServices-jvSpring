package com.example.chat_service.chat.service;

import com.example.chat_service.chat.document.ChatRoomDocument;
import com.example.chat_service.chat.dto.ChatDtos;
import com.example.chat_service.chat.repository.ChatRoomRepository;
import java.security.Principal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Component
public class ChatPresenceTracker {
  private final ConcurrentMap<String,Set<String>> sessions=new ConcurrentHashMap<>();
  private final ChatRoomRepository rooms;
  private final SimpMessagingTemplate messaging;
  public ChatPresenceTracker(ChatRoomRepository rooms,SimpMessagingTemplate messaging){this.rooms=rooms;this.messaging=messaging;}

  @EventListener
  public void connected(SessionConnectedEvent event){
    Principal principal=event.getUser();
    String sessionId=StompHeaderAccessor.wrap(event.getMessage()).getSessionId();
    if(principal==null||sessionId==null)return;
    String userId=principal.getName();
    AtomicBoolean first=new AtomicBoolean(false);
    sessions.compute(userId,(key,current)->{
      Set<String> active=current==null?ConcurrentHashMap.newKeySet():current;
      if(active.isEmpty())first.set(true);
      active.add(sessionId);
      return active;
    });
    if(first.get())broadcast(userId,"PRESENCE_ONLINE");
  }

  @EventListener
  public void disconnected(SessionDisconnectEvent event){
    Principal principal=event.getUser();
    if(principal==null)return;
    String userId=principal.getName();
    AtomicBoolean offline=new AtomicBoolean(false);
    sessions.computeIfPresent(userId,(key,active)->{
      active.remove(event.getSessionId());
      if(active.isEmpty()){offline.set(true);return null;}
      return active;
    });
    if(offline.get())broadcast(userId,"PRESENCE_OFFLINE");
  }

  public boolean isOnline(UUID userId){
    Set<String> active=sessions.get(userId.toString());
    return active!=null&&!active.isEmpty();
  }

  private void broadcast(String userId,String type){
    for(ChatRoomDocument room:rooms.findByParticipantIdsContainingOrderByUpdatedAtDesc(userId)){
      ChatDtos.ChatRealtimeEvent event=new ChatDtos.ChatRealtimeEvent(type,room.getId(),null,userId,Instant.now());
      room.getParticipantIds().stream().filter(id->!id.equals(userId))
        .forEach(id->messaging.convertAndSendToUser(id,"/queue/chat",event));
    }
  }
}
