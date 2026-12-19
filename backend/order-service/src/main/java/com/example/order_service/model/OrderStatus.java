package com.example.order_service.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * Customer-visible lifecycle of one seller order.
 * Shipment creation and carrier pickup are deliberately separate transitions.
 */
public enum OrderStatus {
  PROCESSING,
  PENDING,
  FAILED,
  CONFIRMED,
  PACKING,
  CANT_DELIVER,
  READY,
  PICKUP,
  COMPLETED,
  RETURN,
  CANCELLED;

  public boolean canTransitionTo(OrderStatus target) {
    if (target == null || target == this) return target == this;
    return TRANSITIONS.get(this).contains(target);
  }

  private static final java.util.Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = java.util.Map.of(
    PROCESSING, EnumSet.of(PENDING, FAILED, CANCELLED),
    PENDING, EnumSet.of(CONFIRMED, FAILED, CANCELLED),
    FAILED, EnumSet.noneOf(OrderStatus.class),
    CONFIRMED, EnumSet.of(PACKING, CANT_DELIVER, CANCELLED),
    PACKING, EnumSet.of(READY, CANT_DELIVER, CANCELLED),
    CANT_DELIVER, EnumSet.of(PACKING, CANCELLED),
    READY, EnumSet.of(PICKUP, CANT_DELIVER, CANCELLED),
    PICKUP, EnumSet.of(COMPLETED, RETURN),
    COMPLETED, EnumSet.noneOf(OrderStatus.class),
    RETURN, EnumSet.noneOf(OrderStatus.class),
    CANCELLED, EnumSet.noneOf(OrderStatus.class)
  );

  public boolean isTerminal() {
    return this == FAILED || this == COMPLETED || this == RETURN || this == CANCELLED;
  }

  public boolean allowsCustomerCancellation() {
    return EnumSet.of(PROCESSING, PENDING, CONFIRMED, PACKING, CANT_DELIVER, READY).contains(this);
  }
}
