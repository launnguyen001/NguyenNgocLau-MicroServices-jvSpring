package com.example.chat_service.notification.consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.chat_service.client.UserDirectoryClient;
import com.example.chat_service.notification.document.NotificationDocument;
import com.example.chat_service.notification.repository.NotificationPreferenceRepository;
import com.example.chat_service.notification.repository.NotificationRepository;
import tools.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class NotificationEventConsumerTest {
  @Mock UserDirectoryClient directory;
  @Mock NotificationRepository notifications;
  @Mock NotificationPreferenceRepository preferences;
  @Mock SimpMessagingTemplate messaging;
  NotificationEventConsumer consumer;
  final UUID recipient=UUID.randomUUID();
  final String eventId=UUID.randomUUID().toString();

  @BeforeEach void setUp(){
    consumer=new NotificationEventConsumer(new ObjectMapper(),directory,notifications,preferences,messaging);
  }

  @Test void persistsAndPushesNotificationForUserRecipient(){
    when(directory.getUser(recipient)).thenReturn(new UserDirectoryClient.UserSnapshot(recipient,"Customer",null));
    when(notifications.existsByEventIdAndRecipientId(eventId,recipient.toString())).thenReturn(false);
    when(preferences.findByUserId(recipient.toString())).thenReturn(Optional.empty());
    when(notifications.save(any(NotificationDocument.class))).thenAnswer(invocation->invocation.getArgument(0));

    String event="""
      {"eventId":"%s","eventType":"user.registered.v1","aggregateType":"USER","aggregateId":"%s",
       "payload":{"userId":"%s","displayName":"Customer"},"recipient":{"type":"USER","userId":"%s"}}
      """.formatted(eventId,recipient,recipient,recipient);

    consumer.consume(event);

    ArgumentCaptor<NotificationDocument> captor=ArgumentCaptor.forClass(NotificationDocument.class);
    verify(notifications).save(captor.capture());
    assertEquals(recipient.toString(),captor.getValue().getRecipientId());
    assertEquals("Chào mừng bạn đến marketplace",captor.getValue().getTitle());
    verify(messaging).convertAndSendToUser(eq(recipient.toString()),eq("/queue/notifications"),any());
  }

  @Test void ignoresDuplicateEventRecipientPair(){
    when(notifications.existsByEventIdAndRecipientId(eventId,recipient.toString())).thenReturn(true);
    when(directory.getUser(recipient)).thenReturn(new UserDirectoryClient.UserSnapshot(recipient,"Customer",null));
    String event="""
      {"eventId":"%s","eventType":"user.registered.v1","aggregateType":"USER","aggregateId":"%s",
       "payload":{"userId":"%s","displayName":"Customer"},"recipient":{"type":"USER","userId":"%s"}}
      """.formatted(eventId,recipient,recipient,recipient);

    consumer.consume(event);

    verify(notifications,never()).save(any());
    verify(messaging,never()).convertAndSendToUser(anyString(),anyString(),any());
  }
}
