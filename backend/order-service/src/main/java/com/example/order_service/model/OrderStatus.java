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

  private static final java.util.Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = java.util.Map.ofEntries(
    java.util.Map.entry(PROCESSING, EnumSet.of(PENDING, FAILED, CANCELLED)),
    java.util.Map.entry(PENDING, EnumSet.of(CONFIRMED, FAILED, CANCELLED)),
    java.util.Map.entry(FAILED, EnumSet.noneOf(OrderStatus.class)),
    java.util.Map.entry(CONFIRMED, EnumSet.of(PACKING, CANT_DELIVER, CANCELLED)),
    java.util.Map.entry(PACKING, EnumSet.of(READY, PICKUP, CANT_DELIVER, CANCELLED)),
    java.util.Map.entry(CANT_DELIVER, EnumSet.of(PACKING, CANCELLED)),
    java.util.Map.entry(READY, EnumSet.of(PICKUP, CANT_DELIVER, CANCELLED)),
    java.util.Map.entry(PICKUP, EnumSet.of(COMPLETED, RETURN)),
    java.util.Map.entry(COMPLETED, EnumSet.noneOf(OrderStatus.class)),
    java.util.Map.entry(RETURN, EnumSet.noneOf(OrderStatus.class)),
    java.util.Map.entry(CANCELLED, EnumSet.noneOf(OrderStatus.class))
  );

  public boolean isTerminal() {
    return this == FAILED || this == COMPLETED || this == RETURN || this == CANCELLED;
  }

  public boolean allowsCustomerCancellation() {
    return EnumSet.of(PROCESSING, PENDING, CONFIRMED, PACKING, CANT_DELIVER, READY).contains(this);
  }
}
