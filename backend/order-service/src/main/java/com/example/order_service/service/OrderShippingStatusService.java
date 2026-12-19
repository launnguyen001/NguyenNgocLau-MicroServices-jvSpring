package com.example.order_service.service;

import com.example.order_service.client.CheckoutClients;
import com.example.order_service.entity.OrderEntity;
import com.example.order_service.entity.OrderItemEntity;
import com.example.order_service.model.OrderStatus;
import com.example.order_service.repository.OrderPersistence;
import com.example.order_service.repository.OrderRepository;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Applies Shipping-owned milestones and compensates inventory on terminal delivery failure. */
@Service
public class OrderShippingStatusService {
  private final OrderRepository orders;
  private final OrderPersistence persistence;
  private final CheckoutClients clients;

  public OrderShippingStatusService(OrderRepository orders, OrderPersistence persistence, CheckoutClients clients) {
    this.orders = orders;
    this.persistence = persistence;
    this.clients = clients;
  }

  @Transactional
  public void apply(UUID orderId, String shipmentStatus, String reasonCode,
      String reasonDescription, String responsibleParty) {
    OrderEntity order = orders.findLockedById(orderId).orElse(null);
    if (order == null) return;

    OrderStatus target = switch (shipmentStatus) {
      case "PICKED_UP" -> OrderStatus.PICKUP;
      case "IN_TRANSIT" -> OrderStatus.IN_TRANSIT;
      case "DELIVERED" -> OrderStatus.COMPLETED;
      case "CANT_DELIVER", "CREATE_FAILED" -> OrderStatus.CANT_DELIVER;
      default -> null;
    };
    if (target == null) return;

    OrderStatus current = OrderStatus.valueOf(order.getStatus());
    if (current == target || !current.canTransitionTo(target)) return;

    if (target == OrderStatus.CANT_DELIVER) releaseInventory(order);
    persistence.markShippingStatus(orderId, shipmentStatus, reasonCode, reasonDescription, responsibleParty);
  }

  private void releaseInventory(OrderEntity order) {
    for (OrderItemEntity item : order.getItems()) {
      if (item.getReservationId() == null) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
            "Cannot release inventory: order item has no reservation reference.");
      }
      CheckoutClients.Reservation reservation = clients.reservation(item.getReservationId());
      if (reservation == null) {
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
            "Product Service returned no inventory reservation.");
      }
      switch (reservation.reservationStatus()) {
        case "ACTIVE" -> clients.release(item.getReservationId());
        case "COMMITTED" -> clients.restock(item.getInventoryId(), item.getQuantity(),
            "order-cant-deliver:" + order.getId() + ":" + item.getId(),
            "Admin confirmed shipment cannot be delivered; return stock to available inventory.");
        case "RELEASED", "EXPIRED" -> { }
        default -> throw new ResponseStatusException(HttpStatus.CONFLICT,
            "Inventory reservation cannot be released from state " + reservation.reservationStatus() + ".");
      }
    }
  }
}
