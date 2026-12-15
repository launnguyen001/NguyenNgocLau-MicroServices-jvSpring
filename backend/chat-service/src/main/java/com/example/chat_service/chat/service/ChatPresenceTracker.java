package com.example.chat_service.chat.service;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class ChatPresenceTracker {
  private final Map<String, Set<String>> sessionsByUser = new ConcurrentHashMap<>();
  private final Map<String, Instant> lastSeenByUser = new ConcurrentHashMap<>();

  public void online(String userId, String sessionId) {
    sessionsByUser
        .computeIfAbsent(userId, ignored -> ConcurrentHashMap.newKeySet())
        .add(sessionId);
    lastSeenByUser.put(userId, Instant.now());
  }

  public void offline(String userId, String sessionId) {
    Set<String> sessions = sessionsByUser.get(userId);
    if (sessions == null) {
      lastSeenByUser.put(userId, Instant.now());
      return;
    }

    sessions.remove(sessionId);
    if (sessions.isEmpty()) {
      sessionsByUser.remove(userId);
      lastSeenByUser.put(userId, Instant.now());
    }
  }

  public boolean isOnline(String userId) {
    Set<String> sessions = sessionsByUser.get(userId);
    return sessions != null && !sessions.isEmpty();
  }

  public Instant lastSeen(String userId) {
    return lastSeenByUser.get(userId);
  }
}
