package com.example.chat_service.notification.repository;

import com.example.chat_service.notification.document.NotificationPreferenceDocument;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface NotificationPreferenceRepository extends MongoRepository<NotificationPreferenceDocument,String>{
  Optional<NotificationPreferenceDocument> findByUserId(String userId);
}