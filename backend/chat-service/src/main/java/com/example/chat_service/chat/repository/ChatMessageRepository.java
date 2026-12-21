package com.example.chat_service.chat.repository;

import com.example.chat_service.chat.document.ChatMessageDocument;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ChatMessageRepository extends MongoRepository<ChatMessageDocument,String>{
  List<ChatMessageDocument> findByRoomIdOrderByCreatedAtDesc(String roomId,Pageable pageable);
  long countByRoomIdAndCreatedAtAfterAndSenderIdNot(String roomId,Instant after,String senderId);
  long countByRoomIdAndSenderIdNot(String roomId,String senderId);
}