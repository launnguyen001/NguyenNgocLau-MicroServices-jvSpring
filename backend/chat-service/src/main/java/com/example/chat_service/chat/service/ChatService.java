package com.example.chat_service.chat.service;

import com.example.chat_service.chat.document.*;
import com.example.chat_service.chat.dto.ChatDtos;
import com.example.chat_service.chat.repository.*;
import com.example.chat_service.client.UserDirectoryClient;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ChatService {
  private final ChatRoomRepository rooms; private final ChatMessageRepository messages;
  private final ChatReadStateRepository readStates; private final UserDirectoryClient directory;
  private final SimpMessagingTemplate messaging;
  public ChatService(ChatRoomRepository rooms,ChatMessageRepository messages,ChatReadStateRepository readStates,
      UserDirectoryClient directory,SimpMessagingTemplate messaging){
    this.rooms=rooms;this.messages=messages;this.readStates=readStates;this.directory=directory;this.messaging=messaging;
  }

  public ChatDtos.ConversationResponse createDirect(UUID actor,UUID peer){
    if(actor.equals(peer))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Cannot chat with yourself.");
    if(directory.getUser(peer)==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Chat participant is not active.");
    List<String> ids=new ArrayList<>(List.of(actor.toString(),peer.toString()));Collections.sort(ids);
    String key=String.join(":",ids);
    ChatRoomDocument room=rooms.findByConversationKey(key).orElseGet(()->{
      ChatRoomDocument r=new ChatRoomDocument();r.setId(UUID.randomUUID().toString());r.setConversationKey(key);
      r.setRoomType("DIRECT");r.setParticipantIds(ids);r.setCreatedBy(actor.toString());r.setCreatedAt(Instant.now());r.setUpdatedAt(Instant.now());
      try{return rooms.save(r);}catch(org.springframework.dao.DuplicateKeyException ex){return rooms.findByConversationKey(key).orElseThrow(()->ex);}
    });
    return response(room,actor.toString());
  }

  public ChatDtos.ConversationResponse createGroup(UUID actor,ChatDtos.GroupConversationRequest request){
    Set<String> ids=new LinkedHashSet<>();ids.add(actor.toString());request.participantIds().forEach(x->ids.add(x.toString()));
    if(ids.size()<3)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Group chat requires at least three participants.");
    for(String id:ids){if(!id.equals(actor.toString())&&directory.getUser(UUID.fromString(id))==null)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"A group participant is not active.");}
    ChatRoomDocument r=new ChatRoomDocument();r.setId(UUID.randomUUID().toString());r.setConversationKey("GROUP:"+r.getId());r.setRoomType("GROUP");
    r.setName(request.name().trim());r.setParticipantIds(new ArrayList<>(ids));r.setCreatedBy(actor.toString());
    r.setCreatedAt(Instant.now());r.setUpdatedAt(Instant.now());return response(rooms.save(r),actor.toString());
  }

  public List<UserDirectoryClient.UserSnapshot> searchUsers(String query,int limit){return directory.search(query,limit);}

  public List<ChatDtos.ConversationResponse> listConversations(UUID actor){
    return rooms.findByParticipantIdsContainingOrderByUpdatedAtDesc(actor.toString()).stream().map(r->response(r,actor.toString())).toList();
  }

  public List<ChatDtos.MessageResponse> listMessages(UUID actor,String roomId,int page,int size){
    requireMember(roomId,actor.toString());
    return messages.findByRoomIdOrderByCreatedAtDesc(roomId,PageRequest.of(Math.max(0,page),Math.max(1,Math.min(size,100)),
      Sort.by(Sort.Direction.DESC,"createdAt"))).stream().map(this::messageResponse).toList();
  }

  public ChatDtos.MessageResponse sendMessage(UUID actor,String roomId,String content){
    ChatRoomDocument room=requireMember(roomId,actor.toString());String clean=content==null?"":content.trim();
    if(clean.isBlank()||clean.length()>5000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Message must contain 1-5000 characters.");
    Instant now=Instant.now();ChatMessageDocument m=new ChatMessageDocument();m.setId(UUID.randomUUID().toString());
    m.setRoomId(roomId);m.setSenderId(actor.toString());m.setContent(clean);m.setCreatedAt(now);messages.save(m);
    room.setLastMessagePreview(clean.length()>160?clean.substring(0,160):clean);room.setLastMessageAt(now);room.setUpdatedAt(now);rooms.save(room);
    ChatDtos.MessageResponse response=messageResponse(m);
    ChatDtos.ChatRealtimeEvent event=new ChatDtos.ChatRealtimeEvent("MESSAGE_CREATED",roomId,response,actor.toString(),now);
    room.getParticipantIds().forEach(id->messaging.convertAndSendToUser(id,"/queue/chat",event));return response;
  }

  public void markRead(UUID actor,String roomId,String lastMessageId){
    ChatRoomDocument room=requireMember(roomId,actor.toString());
    ChatReadStateDocument state=readStates.findByRoomIdAndUserId(roomId,actor.toString()).orElseGet(ChatReadStateDocument::new);
    if(state.getId()==null)state.setId(UUID.randomUUID().toString());
    state.setRoomId(roomId);state.setUserId(actor.toString());state.setLastReadMessageId(lastMessageId);state.setReadAt(Instant.now());readStates.save(state);
    ChatDtos.ChatRealtimeEvent event=new ChatDtos.ChatRealtimeEvent("READ",roomId,null,actor.toString(),state.getReadAt());
    room.getParticipantIds().stream().filter(id->!id.equals(actor.toString())).forEach(id->messaging.convertAndSendToUser(id,"/queue/chat",event));
  }

  public void typing(UUID actor,String roomId,boolean typing){
    ChatRoomDocument room=requireMember(roomId,actor.toString());
    ChatDtos.ChatRealtimeEvent event=new ChatDtos.ChatRealtimeEvent(typing?"TYPING":"STOP_TYPING",roomId,null,actor.toString(),Instant.now());
    room.getParticipantIds().stream().filter(id->!id.equals(actor.toString())).forEach(id->messaging.convertAndSendToUser(id,"/queue/chat",event));
  }

  private ChatRoomDocument requireMember(String roomId,String userId){
    ChatRoomDocument room=rooms.findById(roomId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Conversation not found."));
    if(!room.getParticipantIds().contains(userId))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Not a conversation participant.");return room;
  }
  private ChatDtos.ConversationResponse response(ChatRoomDocument r,String userId){
    ChatReadStateDocument state=readStates.findByRoomIdAndUserId(r.getId(),userId).orElse(null);
    long unread=state==null?messages.countByRoomIdAndSenderIdNot(r.getId(),userId):
      messages.countByRoomIdAndCreatedAtAfterAndSenderIdNot(r.getId(),state.getReadAt(),userId);
    List<ChatDtos.ParticipantResponse> participants=r.getParticipantIds().stream()
      .map(UUID::fromString).map(this::participantSnapshot).toList();
    return new ChatDtos.ConversationResponse(r.getId(),r.getRoomType(),r.getName(),participants,r.getLastMessagePreview(),r.getLastMessageAt(),unread,r.getCreatedAt(),r.getUpdatedAt());
  }
  private ChatDtos.ParticipantResponse participantSnapshot(UUID id){
    try{
      UserDirectoryClient.UserSnapshot user=directory.getUser(id);
      return new ChatDtos.ParticipantResponse(id,user==null?"Tài khoản không khả dụng":user.displayName(),user==null?null:user.avatarUrl());
    }catch(ResponseStatusException ex){
      if(ex.getStatusCode().value()!=HttpStatus.SERVICE_UNAVAILABLE.value())throw ex;
      return new ChatDtos.ParticipantResponse(id,"User "+id.toString().substring(0,8),null);
    }
  }
  private ChatDtos.MessageResponse messageResponse(ChatMessageDocument m){
    return new ChatDtos.MessageResponse(m.getId(),m.getRoomId(),m.getSenderId(),m.getContent(),m.getCreatedAt(),m.getEditedAt(),m.getDeletedAt());
  }
}