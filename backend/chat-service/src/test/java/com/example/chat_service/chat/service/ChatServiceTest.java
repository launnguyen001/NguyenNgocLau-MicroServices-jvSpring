package com.example.chat_service.chat.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.chat_service.chat.document.ChatRoomDocument;
import com.example.chat_service.chat.repository.ChatMessageRepository;
import com.example.chat_service.chat.repository.ChatReadStateRepository;
import com.example.chat_service.chat.repository.ChatRoomRepository;
import com.example.chat_service.client.UserDirectoryClient;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {
  @Mock ChatRoomRepository rooms;
  @Mock ChatMessageRepository messages;
  @Mock ChatReadStateRepository readStates;
  @Mock UserDirectoryClient directory;
  @Mock SimpMessagingTemplate messaging;
  ChatService service;

  @BeforeEach void setUp(){service=new ChatService(rooms,messages,readStates,directory,messaging);}

  @Test void createsDeterministicPrivateConversation(){
    UUID actor=UUID.fromString("00000000-0000-0000-0000-000000000002");
    UUID peer=UUID.fromString("00000000-0000-0000-0000-000000000001");
    when(directory.getUser(any(UUID.class))).thenReturn(new UserDirectoryClient.UserSnapshot(peer,"Peer",null,null));
    when(rooms.findByConversationKey(peer+":"+actor)).thenReturn(Optional.empty());
    when(rooms.save(any(ChatRoomDocument.class))).thenAnswer(invocation->invocation.getArgument(0));
    when(readStates.findByRoomIdAndUserId(anyString(),anyString())).thenReturn(Optional.empty());
    when(messages.countByRoomIdAndSenderIdNot(anyString(),anyString())).thenReturn(0L);

    var response=service.createDirect(actor,peer);

    assertEquals("DIRECT",response.roomType());
    assertEquals(2,response.participants().size());
    verify(rooms).save(argThat(room->(peer+":"+actor).equals(room.getConversationKey())));
  }

  @Test void rejectsMessageFromNonParticipant(){
    UUID actor=UUID.randomUUID();
    ChatRoomDocument room=new ChatRoomDocument();room.setId("room-1");room.setParticipantIds(List.of(UUID.randomUUID().toString()));
    when(rooms.findById("room-1")).thenReturn(Optional.of(room));
    assertThrows(ResponseStatusException.class,()->service.sendMessage(actor,"room-1","hello"));
    verify(messages,never()).save(any());
  }

  @Test void persistsAndPushesMessageToEveryParticipant(){
    UUID actor=UUID.randomUUID();String peer=UUID.randomUUID().toString();
    ChatRoomDocument room=new ChatRoomDocument();room.setId("room-1");room.setParticipantIds(List.of(actor.toString(),peer));
    when(rooms.findById("room-1")).thenReturn(Optional.of(room));
    when(messages.save(any())).thenAnswer(invocation->invocation.getArgument(0));
    when(rooms.save(any())).thenAnswer(invocation->invocation.getArgument(0));

    var response=service.sendMessage(actor,"room-1"," hello ");

    assertEquals("hello",response.content());
    verify(messaging).convertAndSendToUser(eq(actor.toString()),eq("/queue/chat"),any());
    verify(messaging).convertAndSendToUser(eq(peer),eq("/queue/chat"),any());
  }
}
