package com.example.chat_service.chat.repository;

import com.example.chat_service.chat.document.ChatRoomDocument;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ChatRoomRepository extends MongoRepository<ChatRoomDocument,String>{
  Optional<ChatRoomDocument> findByConversationKey(String key);
  List<ChatRoomDocument> findByParticipantIdsContainingOrderByUpdatedAtDesc(String participantId);
}