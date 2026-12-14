package com.example.chat_service.notification.service;

import com.example.chat_service.notification.document.*;
import com.example.chat_service.notification.dto.NotificationDtos;
import com.example.chat_service.notification.repository.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class NotificationService {
  private final NotificationRepository notifications;
  private final NotificationPreferenceRepository preferences;
  public NotificationService(NotificationRepository n,NotificationPreferenceRepository p){notifications=n;preferences=p;}

  public List<NotificationDtos.Response> list(UUID userId,int page,int size){
    return notifications.findByRecipientIdOrderByCreatedAtDesc(userId.toString(),
      PageRequest.of(Math.max(0,page),Math.max(1,Math.min(size,100)),Sort.by(Sort.Direction.DESC,"createdAt")))
      .stream().map(this::response).toList();
  }
  public NotificationDtos.UnreadCount unreadCount(UUID userId){
    return new NotificationDtos.UnreadCount(notifications.countByRecipientIdAndIsReadFalse(userId.toString()));
  }
  public NotificationDtos.Response markRead(UUID userId,String id){
    NotificationDocument n=notifications.findByIdAndRecipientId(id,userId.toString())
      .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Notification not found."));
    if(!n.isRead()){n.setRead(true);n.setReadAt(Instant.now());n=notifications.save(n);}
    return response(n);
  }
  public long markAllRead(UUID userId){
    List<NotificationDocument> unread=notifications.findByRecipientIdOrderByCreatedAtDesc(userId.toString(),
      PageRequest.of(0,1000)).stream().filter(n->!n.isRead()).toList();
    Instant now=Instant.now();unread.forEach(n->{n.setRead(true);n.setReadAt(now);});notifications.saveAll(unread);
    return unread.size();
  }
  public void delete(UUID userId,String id){
    if(notifications.deleteByRecipientIdAndId(userId.toString(),id)==0)
      throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Notification not found.");
  }
  public NotificationDtos.PreferenceResponse getPreferences(UUID userId){
    NotificationPreferenceDocument p=preferences.findByUserId(userId.toString()).orElseGet(()->defaults(userId));
    return new NotificationDtos.PreferenceResponse(p.isInAppEnabled(),p.isEmailEnabled(),p.getMutedTypes(),p.getUpdatedAt());
  }
  public NotificationDtos.PreferenceResponse updatePreferences(UUID userId,NotificationDtos.PreferenceRequest request){
    NotificationPreferenceDocument p=preferences.findByUserId(userId.toString()).orElseGet(()->defaults(userId));
    p.setInAppEnabled(request.inAppEnabled());p.setEmailEnabled(request.emailEnabled());
    p.setMutedTypes(request.mutedTypes()==null?List.of():request.mutedTypes().stream().distinct().toList());p.setUpdatedAt(Instant.now());
    return new NotificationDtos.PreferenceResponse(p.isInAppEnabled(),p.isEmailEnabled(),p.getMutedTypes(),preferences.save(p).getUpdatedAt());
  }
  private NotificationPreferenceDocument defaults(UUID userId){
    NotificationPreferenceDocument p=new NotificationPreferenceDocument();p.setId(UUID.randomUUID().toString());p.setUserId(userId.toString());p.setUpdatedAt(Instant.now());return p;
  }
  private NotificationDtos.Response response(NotificationDocument n){
    return new NotificationDtos.Response(n.getId(),n.getType(),n.getTitle(),n.getMessage(),n.getReferenceType(),n.getReferenceId(),n.isRead(),n.getCreatedAt(),n.getReadAt());
  }
}