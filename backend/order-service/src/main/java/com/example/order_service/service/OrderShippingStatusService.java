package com.example.order_service.service;

import com.example.order_service.entity.OrderEntity;
import com.example.order_service.model.OrderStatus;
import com.example.order_service.repository.OrderPersistence;
import com.example.order_service.repository.OrderRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Applies Shipping-owned milestones and delegates terminal delivery outcomes to the Order Saga. */
@Service
public class OrderShippingStatusService {
  private final OrderRepository orders;
  private final OrderPersistence persistence;

  public OrderShippingStatusService(OrderRepository orders, OrderPersistence persistence) {
    this.orders = orders;
    this.persistence = persistence;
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
      case "RETURN" -> OrderStatus.RETURN;
      default -> null;
    };
    if (target == null) return;

    OrderStatus current = OrderStatus.valueOf(order.getStatus());
    if (current == target || current.isTerminal()) return;
    if (!current.canTransitionTo(target)) {
      if (progress(current) > progress(target)) return;
      throw new IllegalStateException("Out-of-order shipment event: " + current + " -> " + target);
    }

    if (target == OrderStatus.CANT_DELIVER || target == OrderStatus.RETURN) {
      String fallbackCode = target == OrderStatus.RETURN ? "SHIPMENT_RETURNED" : "SHIPMENT_CANT_DELIVER";
      String fallbackDescription = target == OrderStatus.RETURN
          ? "Shipping reported that the shipment was returned to the seller."
          : "Shipping reported that this shipment cannot be delivered.";
      persistence.requestCancellation(order, target.name(), "SHIPPING",
          reasonCode == null || reasonCode.isBlank() ? fallbackCode : reasonCode,
          reasonDescription == null || reasonDescription.isBlank() ? fallbackDescription : reasonDescription);
      return;
    }

    persistence.markShippingStatus(orderId, shipmentStatus, reasonCode, reasonDescription, responsibleParty);
  }

  private int progress(OrderStatus status) {
    return switch (status) {
      case PROCESSING -> 0;
      case PENDING -> 1;
      case FAILED -> 2;
      case CONFIRMED -> 3;
      case PACKING -> 4;
      case READY -> 5;
      case PICKUP -> 6;
      case IN_TRANSIT -> 7;
      case COMPLETED -> 8;
      case CANT_DELIVER, RETURN, CANCELLED -> 9;
    };
  }
}
