package com.example.chat_service.chat.repository;

import com.example.chat_service.chat.document.ChatReadStateDocument;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ChatReadStateRepository extends MongoRepository<ChatReadStateDocument,String>{
  Optional<ChatReadStateDocument> findByRoomIdAndUserId(String roomId,String userId);
}