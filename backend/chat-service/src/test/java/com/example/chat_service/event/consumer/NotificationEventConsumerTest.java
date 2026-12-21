package com.example.chat_service.event.consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.example.chat_service.client.UserDirectoryClient;
import com.example.chat_service.notification.document.NotificationDocument;
import com.example.chat_service.notification.repository.NotificationPreferenceRepository;
import com.example.chat_service.notification.repository.NotificationRepository;
import tools.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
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
    when(directory.getUser(recipient)).thenReturn(new UserDirectoryClient.UserSnapshot(recipient,"Customer",null,null));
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

  @Test void createsCustomerNotificationFromOrderOutboxEvent(){
    String orderId=UUID.randomUUID().toString();
    when(directory.getUser(recipient)).thenReturn(new UserDirectoryClient.UserSnapshot(recipient,"Customer",null,null));
    when(notifications.existsByEventIdAndRecipientId(eventId,recipient.toString())).thenReturn(false);
    when(preferences.findByUserId(recipient.toString())).thenReturn(Optional.empty());
    when(notifications.save(any(NotificationDocument.class))).thenAnswer(invocation->invocation.getArgument(0));
    String payload="""
      {"eventId":"%s","eventType":"order.created.v1","eventVersion":1,"occurredAt":"2026-12-16T00:00:00Z",
       "producer":"order-service","aggregateType":"ORDER","aggregateId":"%s",
       "payload":{"orderId":"%s","customerId":"%s","status":"PENDING","items":[],"subtotal":100000,"currency":"VND"}}
      """.formatted(eventId,orderId,orderId,recipient);
    consumer.consumeOrderShipping(new ConsumerRecord<>("order.created.v1",0,7L,orderId,payload));
    ArgumentCaptor<NotificationDocument> captor=ArgumentCaptor.forClass(NotificationDocument.class);
    verify(notifications).save(captor.capture());
    assertEquals("ORDER",captor.getValue().getReferenceType());
    assertEquals(orderId,captor.getValue().getReferenceId());
    assertEquals("Đơn hàng đã được tiếp nhận",captor.getValue().getTitle());
  }

  @Test void shippingDrivenOrderStatusNotifiesCustomerAndSellerMembers(){
    UUID sellerId=UUID.randomUUID();
    UUID sellerUserId=UUID.randomUUID();
    when(directory.getUser(recipient)).thenReturn(new UserDirectoryClient.UserSnapshot(recipient,"Customer",null,null));
    when(directory.sellerRecipients(sellerId)).thenReturn(java.util.List.of(
      new UserDirectoryClient.UserSnapshot(sellerUserId,"Seller owner",null,null)));
    when(notifications.existsByEventIdAndRecipientId(anyString(),anyString())).thenReturn(false);
    when(preferences.findByUserId(anyString())).thenReturn(Optional.empty());
    when(notifications.save(any(NotificationDocument.class))).thenAnswer(invocation->invocation.getArgument(0));
    String orderId=UUID.randomUUID().toString();
    String payload="""
      {"eventId":"%s","eventType":"order.completed.v1","eventVersion":1,"occurredAt":"2026-12-16T00:00:00Z",
       "producer":"order-service","aggregateType":"ORDER","aggregateId":"%s",
       "payload":{"orderId":"%s","customerId":"%s","status":"COMPLETED","items":[{"sellerId":"%s"}]}}
      """.formatted(eventId,UUID.randomUUID(),orderId,recipient,sellerId);

    consumer.consumeOrderShipping(new ConsumerRecord<>("order.completed.v1",0,8L,orderId,payload));

    ArgumentCaptor<NotificationDocument> captor=ArgumentCaptor.forClass(NotificationDocument.class);
    verify(notifications,times(2)).save(captor.capture());
    assertEquals(java.util.Set.of(recipient.toString(),sellerUserId.toString()),
      captor.getAllValues().stream().map(NotificationDocument::getRecipientId).collect(java.util.stream.Collectors.toSet()));
    verify(messaging,times(2)).convertAndSendToUser(anyString(),eq("/queue/notifications"),any());
  }

  @Test void ignoresDuplicateEventRecipientPair(){
    when(notifications.existsByEventIdAndRecipientId(eventId,recipient.toString())).thenReturn(true);
    when(directory.getUser(recipient)).thenReturn(new UserDirectoryClient.UserSnapshot(recipient,"Customer",null,null));
    String event="""
      {"eventId":"%s","eventType":"user.registered.v1","aggregateType":"USER","aggregateId":"%s",
       "payload":{"userId":"%s","displayName":"Customer"},"recipient":{"type":"USER","userId":"%s"}}
      """.formatted(eventId,recipient,recipient,recipient);

    consumer.consume(event);

    verify(notifications,never()).save(any());
    verify(messaging,never()).convertAndSendToUser(anyString(),anyString(),any());
  }
}
