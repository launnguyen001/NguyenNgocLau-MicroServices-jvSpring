package com.example.chat_service.event.consumer;

import com.example.chat_service.client.UserDirectoryClient;
import com.example.chat_service.client.UserDirectoryClient.UserSnapshot;
import com.example.chat_service.notification.document.NotificationDocument;
import com.example.chat_service.notification.dto.NotificationDtos;
import com.example.chat_service.notification.repository.NotificationPreferenceRepository;
import com.example.chat_service.notification.repository.NotificationRepository;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class NotificationEventConsumer {
  private static final Logger log = LoggerFactory.getLogger(NotificationEventConsumer.class);

  private final ObjectMapper mapper;
  private final UserDirectoryClient directory;
  private final NotificationRepository notifications;
  private final NotificationPreferenceRepository preferences;
  private final SimpMessagingTemplate messaging;

  public NotificationEventConsumer(
      ObjectMapper mapper,
      UserDirectoryClient directory,
      NotificationRepository notifications,
      NotificationPreferenceRepository preferences,
      SimpMessagingTemplate messaging) {
    this.mapper = mapper;
    this.directory = directory;
    this.notifications = notifications;
    this.preferences = preferences;
    this.messaging = messaging;
  }

  @KafkaListener(
      topicPattern = "(user|seller|brand|category|product|listing)\\..*\\.v1",
      groupId = "${spring.kafka.consumer.group-id:chat-notification-consumers}")
  public void consume(String raw) {
    try {
      JsonNode event = mapper.readTree(raw);
      String eventId = text(event, "eventId");
      String eventType = text(event, "eventType");
      String aggregateType = text(event, "aggregateType");
      String aggregateId = text(event, "aggregateId");
      JsonNode payload = event.path("payload");
      JsonNode recipient = event.path("recipient");

      if (eventId == null || eventType == null || recipient.isMissingNode()) {
        throw new IllegalArgumentException("Invalid domain event envelope.");
      }

      List<UserSnapshot> targets = resolveRecipients(recipient);
      for (UserSnapshot target : targets) {
        persistAndPush(eventId, eventType, aggregateType, aggregateId, payload, target);
      }
    } catch (Exception ex) {
      log.error("Could not process notification domain event; Kafka will retry it.", ex);
      throw new IllegalStateException("Notification event processing failed.", ex);
    }
  }

  @KafkaListener(
      topicPattern = "order\\.(created|confirmed|packing|ready|cancel\\.requested|cancelled|cant-deliver|picked-up|in-transit|completed|returned)\\.v1",
      groupId = "${app.kafka.order-notification-group-id:chat-order-notifications}")
  public void consumeOrderShipping(ConsumerRecord<String, String> record) {
    try {
      JsonNode envelope = mapper.readTree(record.value());
      JsonNode event = envelope.path("payload");
      String topic = text(envelope, "eventType");
      String eventId = text(envelope, "eventId");
      if (eventId == null || topic == null || event.isMissingNode()) {
        throw new IllegalArgumentException("Invalid canonical event envelope.");
      }

      String orderId = text(event, "orderId");
      if (orderId == null) {
        throw new IllegalArgumentException("Order/shipment event has no orderId.");
      }

      String customerId = text(event, "customerId");
      if (customerId != null) {
        UserSnapshot customer = directory.getUser(UUID.fromString(customerId));
        if (customer != null) {
          persistAndPush(eventId, topic, "ORDER", orderId, event, customer);
        }
      }

      notifySellersForOrderEvent(eventId, topic, orderId, event);
    } catch (Exception ex) {
      log.error("Could not process order/shipment notification event; Kafka will retry it.", ex);
      throw new IllegalStateException("Order/shipment notification processing failed.", ex);
    }
  }

  private void notifySellersForOrderEvent(String eventId, String topic, String orderId, JsonNode event) {
    String sellerEventType = topic.replace("order.", "seller.order.");
    JsonNode items = event.path("items");
    if (!items.isArray()) {
      return;
    }

    Set<String> sellerIds = new LinkedHashSet<>();
    for (JsonNode item : items) {
      String sellerId = text(item, "sellerId");
      if (sellerId != null) {
        sellerIds.add(sellerId);
      }
    }

    for (String sellerId : sellerIds) {
      for (UserSnapshot sellerUser : directory.sellerRecipients(UUID.fromString(sellerId))) {
        persistAndPush(eventId, sellerEventType, "ORDER", orderId, event, sellerUser);
      }
    }
  }

  private void notifySellersForShipmentEvent(String eventId, String orderId, JsonNode event) {
    String sellerId = text(event, "sellerId");
    if (sellerId == null) {
      return;
    }

    for (UserSnapshot sellerUser : directory.sellerRecipients(UUID.fromString(sellerId))) {
      persistAndPush(eventId, "seller.shipment.status.v1", "ORDER", orderId, event, sellerUser);
    }
  }

  private List<UserSnapshot> resolveRecipients(JsonNode recipient) {
    String type = text(recipient, "type");
    if ("USER".equals(type)) {
      String id = text(recipient, "userId");
      if (id == null) {
        return List.of();
      }
      UserSnapshot user = directory.getUser(UUID.fromString(id));
      return user == null ? List.of() : List.of(user);
    }

    if ("SELLER_MEMBERS".equals(type)) {
      String id = text(recipient, "sellerId");
      return id == null ? List.of() : directory.sellerRecipients(UUID.fromString(id));
    }

    if ("ROLE".equals(type) && "ADMIN".equals(text(recipient, "role"))) {
      return directory.adminRecipients();
    }

    return List.of();
  }

  private void persistAndPush(
      String eventId,
      String eventType,
      String aggregateType,
      String aggregateId,
      JsonNode payload,
      UserSnapshot target) {
    String recipientId = target.userId().toString();
    if (notifications.existsByEventIdAndRecipientId(eventId, recipientId)) {
      return;
    }

    MessageParts parts = message(eventType, payload);
    NotificationDocument notification = new NotificationDocument();
    notification.setId(UUID.randomUUID().toString());
    notification.setEventId(eventId);
    notification.setRecipientId(recipientId);
    notification.setType(eventType.toUpperCase().replace('.', '_'));
    notification.setTitle(parts.title());
    notification.setMessage(parts.message());
    notification.setReferenceType(aggregateType);
    notification.setReferenceId(aggregateId);
    notification.setRead(false);
    notification.setCreatedAt(Instant.now());

    try {
      notifications.save(notification);
    } catch (DuplicateKeyException duplicate) {
      return;
    }

    var preference = preferences.findByUserId(recipientId).orElse(null);
    boolean muted =
        preference != null
            && preference.getMutedTypes() != null
            && preference.getMutedTypes().contains(notification.getType());
    boolean inAppEnabled = preference == null || preference.isInAppEnabled();
    if (inAppEnabled && !muted) {
      messaging.convertAndSendToUser(
          recipientId,
          "/queue/notifications",
          new NotificationDtos.Response(
              notification.getId(),
              notification.getType(),
              notification.getTitle(),
              notification.getMessage(),
              notification.getReferenceType(),
              notification.getReferenceId(),
              notification.isRead(),
              notification.getCreatedAt(),
              notification.getReadAt()));
    }
  }

  private MessageParts message(String type, JsonNode payload) {
    String name = text(payload, "name");
    if (name == null) {
      name = text(payload, "title");
    }
    if (name == null) {
      name = "Marketplace";
    }
    String reason = text(payload, "reason");

    return switch (type) {
      case "order.created.v1" ->
          new MessageParts(
              "Đơn hàng đã được tiếp nhận",
              "Đơn hàng " + text(payload, "orderId") + " đã được tạo thành công.");
      case "order.confirmed.v1" ->
          new MessageParts(
              "Đơn hàng đã được xác nhận",
              "Đơn hàng " + text(payload, "orderId") + " đã được xác nhận.");
      case "order.cancelled.v1" ->
          new MessageParts(
              "Đơn hàng đã hủy",
              "Đơn hàng " + text(payload, "orderId") + " đã được hủy.");
      case "order.packing.v1" ->
          new MessageParts("Đơn hàng đang được đóng gói",
              "Đơn hàng " + text(payload, "orderId") + " đang được cửa hàng chuẩn bị.");
      case "order.ready.v1" ->
          new MessageParts("Đơn hàng đã sẵn sàng bàn giao",
              "Đơn hàng " + text(payload, "orderId") + " đã sẵn sàng cho đơn vị vận chuyển.");
      case "order.cancel.requested.v1" ->
          new MessageParts("Yêu cầu hủy đơn đang được xử lý",
              "Đơn hàng " + text(payload, "orderId") + " đang được xử lý yêu cầu hủy. Trạng thái cuối sẽ được cập nhật sau khi hoàn tất giải phóng tồn kho.");
      case "seller.order.cancel.requested.v1" ->
          new MessageParts("Yêu cầu hủy đơn đang được xử lý",
              "Đơn hàng " + text(payload, "orderId") + " của cửa hàng đang được xử lý yêu cầu hủy.");
      case "order.picked-up.v1" ->
          new MessageParts("Đơn hàng đã được lấy",
              "Đơn hàng " + text(payload, "orderId") + " đã được đơn vị vận chuyển tiếp nhận.");
      case "order.in-transit.v1" ->
          new MessageParts("Đơn hàng đang vận chuyển",
              "Đơn hàng " + text(payload, "orderId") + " đang trên đường giao đến người nhận.");
      case "order.completed.v1" ->
          new MessageParts("Đơn hàng đã giao thành công",
              "Đơn hàng " + text(payload, "orderId") + " đã được giao thành công.");
      case "order.cant-deliver.v1" ->
          new MessageParts("Đơn hàng không thể giao",
              "Đơn hàng " + text(payload, "orderId") + " không thể tiếp tục giao. Lý do: "
                  + (text(payload, "reasonDescription") == null ? "Vui lòng xem chi tiết đơn hàng." : text(payload, "reasonDescription")));
      case "order.returned.v1" ->
          new MessageParts("Đơn hàng đang được hoàn trả",
              "Đơn hàng " + text(payload, "orderId") + " đã chuyển sang quy trình hoàn trả.");
      case "order.shipping-status.changed.v1" -> shipmentMessage(payload);

      case "seller.order.created.v1" ->
          new MessageParts(
              "Bạn có đơn hàng mới",
              "Cửa hàng của bạn vừa nhận được đơn hàng " + text(payload, "orderId") + ".");
      case "seller.order.confirmed.v1" ->
          new MessageParts(
              "Đơn hàng đã xác nhận",
              "Đơn hàng " + text(payload, "orderId") + " của cửa hàng đã được xác nhận.");
      case "seller.order.cancelled.v1" ->
          new MessageParts(
              "Đơn hàng đã hủy",
              "Đơn hàng " + text(payload, "orderId") + " của cửa hàng đã bị hủy.");
      case "seller.order.cant-deliver.v1" ->
          new MessageParts("Đơn hàng không thể giao",
              "Đơn hàng " + text(payload, "orderId") + " của cửa hàng không thể giao. Lý do: "
                  + (text(payload, "reasonDescription") == null ? "Vui lòng xem chi tiết đơn hàng." : text(payload, "reasonDescription")));
      case "seller.order.packing.v1" ->
          new MessageParts("Đơn hàng đang đóng gói", "Cửa hàng đang chuẩn bị đơn hàng " + text(payload, "orderId") + ".");
      case "seller.order.ready.v1" ->
          new MessageParts("Đơn hàng sẵn sàng bàn giao", "Đơn hàng " + text(payload, "orderId") + " đã sẵn sàng bàn giao.");
      case "seller.order.picked-up.v1" ->
          new MessageParts("Đơn hàng đã được lấy", "Đơn hàng " + text(payload, "orderId") + " đã được đơn vị vận chuyển tiếp nhận.");
      case "seller.order.in-transit.v1" ->
          new MessageParts("Đơn hàng đang vận chuyển", "Đơn hàng " + text(payload, "orderId") + " đang trên đường giao.");
      case "seller.order.completed.v1" ->
          new MessageParts("Đơn hàng đã giao", "Đơn hàng " + text(payload, "orderId") + " đã được giao thành công.");
      case "seller.order.returned.v1" ->
          new MessageParts("Đơn hàng đang hoàn trả", "Đơn hàng " + text(payload, "orderId") + " đã chuyển sang quy trình hoàn trả.");
      case "shipment.status.v1", "seller.shipment.status.v1" -> shipmentMessage(payload);
      case "user.registered.v1" ->
          new MessageParts("Chào mừng bạn đến marketplace", "Tài khoản của bạn đã được tạo thành công.");
      case "user.password.changed.v1" ->
          new MessageParts("Mật khẩu đã thay đổi", "Mật khẩu tài khoản vừa được thay đổi.");
      case "seller.created.v1" ->
          new MessageParts(
              "Cửa hàng đã được tạo", name + " đã được tạo và đang chờ hoàn tất thiết lập.");
      case "seller.membership.invited.v1" ->
          new MessageParts(
              "Lời mời tham gia cửa hàng",
              "Bạn được mời tham gia cửa hàng với vai trò " + text(payload, "role") + ".");
      case "seller.membership.accepted.v1" ->
          new MessageParts(
              "Lời mời đã được chấp nhận", "Một thành viên đã chấp nhận lời mời tham gia cửa hàng.");
      case "seller.membership.role-changed.v1" ->
          new MessageParts(
              "Vai trò thành viên đã thay đổi",
              "Vai trò của bạn được cập nhật thành " + text(payload, "role") + ".");
      case "seller.membership.suspended.v1" ->
          new MessageParts(
              "Membership bị tạm ngưng", "Quyền truy cập cửa hàng của bạn đã bị tạm ngưng.");
      case "seller.membership.reactivated.v1" ->
          new MessageParts(
              "Membership được khôi phục", "Quyền truy cập cửa hàng của bạn đã được khôi phục.");
      case "seller.membership.removed.v1" ->
          new MessageParts(
              "Bạn đã bị gỡ khỏi cửa hàng", "Membership của bạn tại cửa hàng đã kết thúc.");
      case "seller.ownership.transferred.v1" ->
          new MessageParts("Thay đổi quyền sở hữu", "Quyền sở hữu cửa hàng đã được chuyển giao.");
      case "seller.verification.submitted.v1" ->
          new MessageParts(
              "Hồ sơ nhà bán đang xét duyệt",
              "Hồ sơ cửa hàng " + name + " đã được gửi để xác minh.");
      case "seller.verification.approved.v1" ->
          new MessageParts(
              "Cửa hàng đã xác minh",
              "Cửa hàng " + name + " đã được xác minh và có thể tiếp tục hoạt động theo quyền được cấp.");
      case "seller.verification.rejected.v1" ->
          new MessageParts(
              "Hồ sơ nhà bán bị từ chối",
              "Hồ sơ xác minh cửa hàng " + name + " chưa được chấp thuận.");
      case "seller.payout.verified.v1" ->
          new MessageParts(
              "Tài khoản nhận tiền đã xác nhận",
              "Tài khoản " + text(payload, "providerCode") + " •••• "
                  + text(payload, "accountReferenceLast4") + " đã được xác nhận.");
      case "seller.payout.rejected.v1" ->
          new MessageParts(
              "Tài khoản nhận tiền cần cập nhật",
              "Tài khoản " + text(payload, "providerCode") + " •••• "
                  + text(payload, "accountReferenceLast4") + " bị từ chối. Lý do: " + reason);
      case "seller.suspended.v1" ->
          new MessageParts(
              "Cửa hàng bị tạm ngưng", "Hoạt động của cửa hàng " + name + " đã bị tạm ngưng.");
      case "seller.reactivated.v1" ->
          new MessageParts(
              "Cửa hàng được khôi phục", "Hoạt động của cửa hàng " + name + " đã được khôi phục.");
      case "seller.closed.v1" ->
          new MessageParts("Cửa hàng đã đóng", "Cửa hàng " + name + " đã được đóng.");
      case "brand.submitted.v1" ->
          new MessageParts("Đã gửi thương hiệu", "Thương hiệu " + name + " đang chờ admin duyệt.");
      case "brand.approved.v1" ->
          new MessageParts("Thương hiệu được duyệt", "Thương hiệu " + name + " đã được phê duyệt.");
      case "brand.suspended.v1" ->
          new MessageParts("Thương hiệu bị tạm ngưng", "Thương hiệu " + name + " đã bị tạm ngưng.");
      case "brand.created.v1" ->
          new MessageParts("Thương hiệu mới", "Thương hiệu " + name + " đã được thêm vào catalog.");
      case "brand.updated.v1" ->
          new MessageParts("Thương hiệu được cập nhật", "Thông tin thương hiệu " + name + " đã thay đổi.");
      case "brand.deleted.v1" ->
          new MessageParts("Thương hiệu đã xóa", "Thương hiệu " + name + " đã được xóa khỏi catalog.");
      case "brand.rejected.v1" ->
          new MessageParts(
              "Thương hiệu bị từ chối", "Thương hiệu " + name + " bị từ chối. " + reason);
      case "category.submitted.v1" ->
          new MessageParts("Đã gửi danh mục", "Danh mục " + name + " đang chờ admin duyệt.");
      case "category.approved.v1" ->
          new MessageParts("Danh mục được duyệt", "Danh mục " + name + " đã được phê duyệt.");
      case "category.suspended.v1" ->
          new MessageParts("Danh mục bị tạm ngưng", "Danh mục " + name + " đã bị tạm ngưng.");
      case "category.created.v1" ->
          new MessageParts("Danh mục mới", "Danh mục " + name + " đã được thêm vào catalog.");
      case "category.updated.v1" ->
          new MessageParts("Danh mục được cập nhật", "Thông tin danh mục " + name + " đã thay đổi.");
      case "category.deleted.v1" ->
          new MessageParts("Danh mục đã xóa", "Danh mục " + name + " đã được xóa khỏi catalog.");
      case "category.rejected.v1" ->
          new MessageParts("Danh mục bị từ chối", "Danh mục " + name + " bị từ chối. " + reason);
      case "product.submitted.v1" ->
          new MessageParts("Đã gửi sản phẩm", "Sản phẩm " + name + " đang chờ admin duyệt.");
      case "product.approved.v1" ->
          new MessageParts(
              "Sản phẩm được duyệt", "Sản phẩm " + name + " đã được phê duyệt trong catalog.");
      case "product.rejected.v1" ->
          new MessageParts("Sản phẩm bị từ chối", "Sản phẩm " + name + " bị từ chối. " + reason);
      case "listing.submitted.v1" ->
          new MessageParts(
              "Listing đang chờ duyệt", "Listing " + name + " đã được gửi để admin kiểm duyệt.");
      case "listing.approved.v1" ->
          new MessageParts("Listing được duyệt", "Listing " + name + " đã được phép hiển thị.");
      case "listing.rejected.v1" ->
          new MessageParts("Listing bị từ chối", "Listing " + name + " bị từ chối. " + reason);
      case "listing.suspended.v1" ->
          new MessageParts("Listing bị tạm ngưng", "Listing " + name + " đã bị tạm ngưng.");
      case "listing.paused.v1" ->
          new MessageParts("Listing đã tạm dừng", "Listing " + name + " đã bị tạm dừng.");
      case "listing.archived.v1" ->
          new MessageParts("Listing đã lưu trữ", "Listing " + name + " đã được lưu trữ.");
      case "listing.deleted.v1" ->
          new MessageParts("Listing đã xóa", "Listing " + name + " đã được xóa khỏi cửa hàng.");
      default ->
          new MessageParts(
              "Cập nhật marketplace",
              "Có một thay đổi mới liên quan đến tài khoản hoặc cửa hàng của bạn.");
    };
  }

  private MessageParts shipmentMessage(JsonNode payload) {
    String status = text(payload, "status");
    String description =
        switch (status == null ? "" : status) {
          case "PICKED_UP" -> "đã được đơn vị vận chuyển nhận";
          case "IN_TRANSIT" -> "đang trên đường giao đến người nhận";
          case "DELIVERED" -> "đã giao thành công";
          case "RETURNED" -> "đã được hoàn về";
          case "CANCELLED" -> "đã bị đơn vị vận chuyển hủy";
          case "CANT_DELIVER" -> "không thể giao đến người nhận";
          default -> "được cập nhật trạng thái: " + status;
        };
    return new MessageParts(
        "Cập nhật vận chuyển đơn hàng " + text(payload, "orderId"),
        "Trạng thái vận chuyển " + description + ".");
  }

  private String text(JsonNode node, String field) {
    JsonNode value = node == null ? null : node.get(field);
    return value == null || value.isNull() ? null : value.asString();
  }

  private record MessageParts(String title, String message) {}
}
