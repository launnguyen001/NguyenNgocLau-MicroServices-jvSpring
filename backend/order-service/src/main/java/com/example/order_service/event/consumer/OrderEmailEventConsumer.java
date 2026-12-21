package com.example.order_service.event.consumer;

import com.example.order_service.integration.OrderEmailSender;

import com.example.order_service.repository.OrderRepository;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class OrderEmailEventConsumer {
  private final ObjectMapper json;
  private final OrderRepository orders;
  private final OrderEmailSender sender;
  public OrderEmailEventConsumer(ObjectMapper json, OrderRepository orders, OrderEmailSender sender) {
    this.json = json;
    this.orders = orders;
    this.sender = sender;
  }

  @KafkaListener(topics = "${app.events.order-created-topic}", groupId = "${app.kafka.email-group-id:order-email-notifications}")
  public void orderCreated(String payload) {
    JsonNode event = read(payload);
    UUID orderId = UUID.fromString(event.path("orderId").asString());
    String email = event.path("customerEmail").asString("");
    sender.send(email, "Xác nhận đơn hàng " + orderId,
      "Đơn hàng " + orderId + " đã được tiếp nhận. Tạm tính: " + event.path("subtotal").asString()
        + " " + event.path("currency").asString() + ". Phí vận chuyển: " + event.path("shippingFee").asString() + " VND.");
  }

  @KafkaListener(topics = "${app.events.order-cancelled-topic}", groupId = "${app.kafka.email-group-id:order-email-notifications}")
  public void orderCancelled(String payload) {
    JsonNode event = read(payload);
    UUID orderId = UUID.fromString(event.path("orderId").asString());
    sender.send(event.path("customerEmail").asString(""), "Đơn hàng " + orderId + " đã hủy",
      "Đơn hàng " + orderId + " đã được hủy thành công.");
  }

  @KafkaListener(topics = "${app.events.shipment-status-topic:shipment.status.v1}", groupId = "${app.kafka.email-group-id:order-email-notifications}")
  public void shipmentStatusChanged(String payload) {
    JsonNode event = read(payload);
    UUID orderId = UUID.fromString(event.path("orderId").asString());
    String status = event.path("status").asString();
    var order = orders.findById(orderId).orElse(null);
    if (order == null) return;
    sender.send(order.getCustomerEmail(), "Cập nhật đơn hàng " + orderId,
      "Tình trạng giao hàng của đơn " + orderId + " đã chuyển sang: " + displayStatus(status) + ".");
  }

  private JsonNode read(String payload) {
    try { return json.readTree(payload).path("payload"); }
    catch (Exception ex) { throw new IllegalArgumentException("Invalid order notification event.", ex); }
  }

  private String displayStatus(String status) {
    return switch (status) {
      case "PICKED_UP" -> "đơn vị vận chuyển đã nhận hàng";
      case "IN_TRANSIT" -> "đang vận chuyển";
      case "DELIVERED" -> "đã giao thành công";
      case "RETURNED" -> "đã hoàn về người bán";
      case "CANCELLED" -> "đơn vị vận chuyển đã hủy vận đơn";
      default -> status;
    };
  }
}
