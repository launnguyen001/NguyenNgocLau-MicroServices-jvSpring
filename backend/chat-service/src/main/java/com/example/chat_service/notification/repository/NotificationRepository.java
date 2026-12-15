package com.example.chat_service.notification.repository;

import com.example.chat_service.notification.document.NotificationDocument;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface NotificationRepository extends MongoRepository<NotificationDocument,String>{
  List<NotificationDocument> findByRecipientIdOrderByCreatedAtDesc(String recipientId,Pageable pageable);
  List<NotificationDocument> findByRecipientIdAndIsReadFalse(String recipientId);
  List<NotificationDocument> findByRecipientIdAndIsReadFalseOrderByCreatedAtDesc(String recipientId);
  long countByRecipientIdAndIsReadFalse(String recipientId);
  boolean existsByEventIdAndRecipientId(String eventId,String recipientId);
  java.util.Optional<NotificationDocument> findByIdAndRecipientId(String id,String recipientId);
  long deleteByRecipientIdAndId(String recipientId,String id);
  long deleteByRecipientId(String recipientId);
  long countByRecipientId(String recipientId);
}
