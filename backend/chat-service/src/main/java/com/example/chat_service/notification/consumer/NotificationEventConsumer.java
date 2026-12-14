package com.example.chat_service.notification.consumer;

import com.example.chat_service.client.UserDirectoryClient;
import com.example.chat_service.client.UserDirectoryClient.UserSnapshot;
import com.example.chat_service.notification.document.NotificationDocument;
import com.example.chat_service.notification.dto.NotificationDtos;
import com.example.chat_service.notification.repository.NotificationPreferenceRepository;
import com.example.chat_service.notification.repository.NotificationRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
public class NotificationEventConsumer {
  private static final Logger log=LoggerFactory.getLogger(NotificationEventConsumer.class);
  private final ObjectMapper mapper;
  private final UserDirectoryClient directory;
  private final NotificationRepository notifications;
  private final NotificationPreferenceRepository preferences;
  private final SimpMessagingTemplate messaging;

  public NotificationEventConsumer(ObjectMapper mapper,UserDirectoryClient directory,
      NotificationRepository notifications,NotificationPreferenceRepository preferences,
      SimpMessagingTemplate messaging){
    this.mapper=mapper;this.directory=directory;this.notifications=notifications;
    this.preferences=preferences;this.messaging=messaging;
  }

  @KafkaListener(topicPattern="(user|seller|brand|category|product|listing)\\..*\\.v1",
      groupId="${spring.kafka.consumer.group-id:chat-notification-consumers}")
  public void consume(String raw){
    try{
      JsonNode event=mapper.readTree(raw);
      String eventId=text(event,"eventId");
      String eventType=text(event,"eventType");
      String aggregateType=text(event,"aggregateType");
      String aggregateId=text(event,"aggregateId");
      JsonNode payload=event.path("payload");
      JsonNode recipient=event.path("recipient");
      if(eventId==null||eventType==null||recipient.isMissingNode())throw new IllegalArgumentException("Invalid domain event envelope.");
      List<UserSnapshot> targets=resolveRecipients(recipient);
      for(UserSnapshot target:targets) persistAndPush(eventId,eventType,aggregateType,aggregateId,payload,target);
    }catch(Exception ex){
      log.error("Could not process notification domain event; Kafka will retry it.",ex);
      throw new IllegalStateException("Notification event processing failed.",ex);
    }
  }

  private List<UserSnapshot> resolveRecipients(JsonNode recipient){
    String type=text(recipient,"type");
    if("USER".equals(type)){
      String id=text(recipient,"userId");
      if(id==null)return List.of();
      UserSnapshot user=directory.getUser(UUID.fromString(id));return user==null?List.of():List.of(user);
    }
    if("SELLER_MEMBERS".equals(type)){
      String id=text(recipient,"sellerId");
      return id==null?List.of():directory.sellerRecipients(UUID.fromString(id));
    }
    if("ROLE".equals(type)&&"ADMIN".equals(text(recipient,"role")))return directory.adminRecipients();
    return List.of();
  }

  private void persistAndPush(String eventId,String eventType,String aggregateType,String aggregateId,
      JsonNode payload,UserSnapshot target){
    String recipientId=target.userId().toString();
    if(notifications.existsByEventIdAndRecipientId(eventId,recipientId))return;
    MessageParts parts=message(eventType,payload);
    NotificationDocument n=new NotificationDocument();
    n.setId(UUID.randomUUID().toString());n.setEventId(eventId);n.setRecipientId(recipientId);
    n.setType(eventType.toUpperCase().replace('.','_'));n.setTitle(parts.title());n.setMessage(parts.message());
    n.setReferenceType(aggregateType);n.setReferenceId(aggregateId);n.setRead(false);n.setCreatedAt(Instant.now());
    try{notifications.save(n);}catch(DuplicateKeyException duplicate){return;}
    var preference=preferences.findByUserId(recipientId).orElse(null);
    boolean muted=preference!=null&&preference.getMutedTypes()!=null&&preference.getMutedTypes().contains(n.getType());
    if(preference==null||preference.isInAppEnabled()){
      if(!muted)messaging.convertAndSendToUser(recipientId,"/queue/notifications",
        new NotificationDtos.Response(n.getId(),n.getType(),n.getTitle(),n.getMessage(),
          n.getReferenceType(),n.getReferenceId(),n.isRead(),n.getCreatedAt(),n.getReadAt()));
    }
  }

  private MessageParts message(String type,JsonNode p){
    String name=text(p,"name");if(name==null)name=text(p,"title");if(name==null)name="Marketplace";
    String reason=text(p,"reason");
    return switch(type){
      case "user.registered.v1" -> new MessageParts("Chào mừng bạn đến marketplace","Tài khoản của bạn đã được tạo thành công.");
      case "user.password.changed.v1" -> new MessageParts("Mật khẩu đã thay đổi","Mật khẩu tài khoản vừa được thay đổi.");
      case "seller.created.v1" -> new MessageParts("Cửa hàng đã được tạo",name+" đã được tạo và đang chờ hoàn tất thiết lập.");
      case "seller.membership.invited.v1" -> new MessageParts("Lời mời tham gia cửa hàng","Bạn được mời tham gia cửa hàng với vai trò "+text(p,"role")+".");
      case "seller.membership.accepted.v1" -> new MessageParts("Lời mời đã được chấp nhận","Một thành viên đã chấp nhận lời mời tham gia cửa hàng.");
      case "seller.membership.role-changed.v1" -> new MessageParts("Vai trò thành viên đã thay đổi","Vai trò của bạn được cập nhật thành "+text(p,"role")+".");
      case "seller.membership.suspended.v1" -> new MessageParts("Membership bị tạm ngưng","Quyền truy cập cửa hàng của bạn đã bị tạm ngưng.");
      case "seller.membership.reactivated.v1" -> new MessageParts("Membership được khôi phục","Quyền truy cập cửa hàng của bạn đã được khôi phục.");
      case "seller.membership.removed.v1" -> new MessageParts("Bạn đã bị gỡ khỏi cửa hàng","Membership của bạn tại cửa hàng đã kết thúc.");
      case "seller.ownership.transferred.v1" -> new MessageParts("Thay đổi quyền sở hữu","Quyền sở hữu cửa hàng đã được chuyển giao.");
      case "seller.verification.submitted.v1" -> new MessageParts("Hồ sơ nhà bán đang xét duyệt","Hồ sơ cửa hàng "+name+" đã được gửi để xác minh.");
      case "seller.verification.approved.v1" -> new MessageParts("Cửa hàng đã xác minh","Cửa hàng "+name+" đã được xác minh và có thể tiếp tục hoạt động theo quyền được cấp.");
      case "seller.verification.rejected.v1" -> new MessageParts("Hồ sơ nhà bán bị từ chối","Hồ sơ xác minh cửa hàng "+name+" chưa được chấp thuận.");
      case "seller.suspended.v1" -> new MessageParts("Cửa hàng bị tạm ngưng","Hoạt động của cửa hàng "+name+" đã bị tạm ngưng.");
      case "seller.reactivated.v1" -> new MessageParts("Cửa hàng được khôi phục","Hoạt động của cửa hàng "+name+" đã được khôi phục.");
      case "seller.closed.v1" -> new MessageParts("Cửa hàng đã đóng","Cửa hàng "+name+" đã được đóng.");
      case "brand.submitted.v1" -> new MessageParts("Đã gửi thương hiệu","Thương hiệu "+name+" đang chờ admin duyệt.");
      case "brand.approved.v1" -> new MessageParts("Thương hiệu được duyệt","Thương hiệu "+name+" đã được phê duyệt.");
      case "brand.rejected.v1" -> new MessageParts("Thương hiệu bị từ chối","Thương hiệu "+name+" bị từ chối. "+reason);
      case "category.submitted.v1" -> new MessageParts("Đã gửi danh mục","Danh mục "+name+" đang chờ admin duyệt.");
      case "category.approved.v1" -> new MessageParts("Danh mục được duyệt","Danh mục "+name+" đã được phê duyệt.");
      case "category.rejected.v1" -> new MessageParts("Danh mục bị từ chối","Danh mục "+name+" bị từ chối. "+reason);
      case "product.submitted.v1" -> new MessageParts("Đã gửi sản phẩm","Sản phẩm "+name+" đang chờ admin duyệt.");
      case "product.approved.v1" -> new MessageParts("Sản phẩm được duyệt","Sản phẩm "+name+" đã được phê duyệt trong catalog.");
      case "product.rejected.v1" -> new MessageParts("Sản phẩm bị từ chối","Sản phẩm "+name+" bị từ chối. "+reason);
      case "listing.submitted.v1" -> new MessageParts("Listing đang chờ duyệt","Listing "+name+" đã được gửi để admin kiểm duyệt.");
      case "listing.approved.v1" -> new MessageParts("Listing được duyệt","Listing "+name+" đã được phép hiển thị.");
      case "listing.rejected.v1" -> new MessageParts("Listing bị từ chối","Listing "+name+" bị từ chối. "+reason);
      case "listing.paused.v1" -> new MessageParts("Listing đã tạm dừng","Listing "+name+" đã bị tạm dừng.");
      case "listing.archived.v1" -> new MessageParts("Listing đã lưu trữ","Listing "+name+" đã được lưu trữ.");
      default -> new MessageParts("Cập nhật marketplace","Có một thay đổi mới liên quan đến tài khoản hoặc cửa hàng của bạn.");
    };
  }

  private String text(JsonNode node,String field){
    JsonNode value=node==null?null:node.get(field);return value==null||value.isNull()?null:value.asText();
  }
  private record MessageParts(String title,String message){}
}
