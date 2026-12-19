package com.example.order_service.model;

import java.util.EnumSet;
import java.util.Set;

/** Customer-visible lifecycle of one seller order. */
public enum OrderStatus {
  PROCESSING,
  PENDING,
  FAILED,
  CONFIRMED,
  PACKING,
  READY,
  PICKUP,
  IN_TRANSIT,
  COMPLETED,
  CANT_DELIVER,
  RETURN,
  CANCELLED;

  public boolean canTransitionTo(OrderStatus target) {
    if (target == null || target == this) return target == this;
    return TRANSITIONS.get(this).contains(target);
  }

  private static final java.util.Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = java.util.Map.ofEntries(
    java.util.Map.entry(PROCESSING, EnumSet.of(PENDING, FAILED, CANCELLED, CANT_DELIVER)),
    java.util.Map.entry(PENDING, EnumSet.of(CONFIRMED, FAILED, CANCELLED, CANT_DELIVER)),
    java.util.Map.entry(FAILED, EnumSet.noneOf(OrderStatus.class)),
    java.util.Map.entry(CONFIRMED, EnumSet.of(PACKING, CANT_DELIVER, CANCELLED)),
    java.util.Map.entry(PACKING, EnumSet.of(READY, CANT_DELIVER, CANCELLED)),
    java.util.Map.entry(READY, EnumSet.of(PICKUP, CANT_DELIVER, CANCELLED)),
    java.util.Map.entry(PICKUP, EnumSet.of(IN_TRANSIT, CANT_DELIVER, RETURN)),
    java.util.Map.entry(IN_TRANSIT, EnumSet.of(COMPLETED, CANT_DELIVER, RETURN)),
    java.util.Map.entry(COMPLETED, EnumSet.noneOf(OrderStatus.class)),
    java.util.Map.entry(CANT_DELIVER, EnumSet.noneOf(OrderStatus.class)),
    java.util.Map.entry(RETURN, EnumSet.noneOf(OrderStatus.class)),
    java.util.Map.entry(CANCELLED, EnumSet.noneOf(OrderStatus.class))
  );

  public boolean isTerminal() {
    return this == FAILED || this == COMPLETED || this == CANT_DELIVER || this == RETURN || this == CANCELLED;
  }

  public boolean allowsCustomerCancellation() {
    return EnumSet.of(PROCESSING, PENDING, CONFIRMED, PACKING, READY).contains(this);
  }
}
