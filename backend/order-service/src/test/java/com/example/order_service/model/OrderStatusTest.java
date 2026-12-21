package com.example.order_service.model;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class OrderStatusTest {
  @Test
  void sellerPackingAndAdminHandoffAreSeparateTransitions() {
    assertTrue(OrderStatus.CONFIRMED.canTransitionTo(OrderStatus.PACKING));
    assertTrue(OrderStatus.PACKING.canTransitionTo(OrderStatus.READY));
    assertTrue(OrderStatus.READY.canTransitionTo(OrderStatus.PICKUP));
    assertFalse(OrderStatus.CONFIRMED.canTransitionTo(OrderStatus.PICKUP));
  }

  @Test
  void inTransitFollowsPickupAndDeliveryCompletesOrder() {
    assertTrue(OrderStatus.PICKUP.canTransitionTo(OrderStatus.IN_TRANSIT));
    assertTrue(OrderStatus.IN_TRANSIT.canTransitionTo(OrderStatus.COMPLETED));
    assertFalse(OrderStatus.PICKUP.canTransitionTo(OrderStatus.COMPLETED));
  }

  @Test
  void cantDeliverIsTerminalAndCannotBeCancelledOrRetried() {
    assertTrue(OrderStatus.READY.canTransitionTo(OrderStatus.CANT_DELIVER));
    assertTrue(OrderStatus.IN_TRANSIT.canTransitionTo(OrderStatus.CANT_DELIVER));
    assertTrue(OrderStatus.CANT_DELIVER.isTerminal());
    assertFalse(OrderStatus.CANT_DELIVER.canTransitionTo(OrderStatus.PACKING));
    assertFalse(OrderStatus.CANT_DELIVER.canTransitionTo(OrderStatus.CANCELLED));
    assertFalse(OrderStatus.CANT_DELIVER.allowsCustomerCancellation());
  }

  @Test
  void customerCannotCancelAfterAdminPickup() {
    assertTrue(OrderStatus.READY.allowsCustomerCancellation());
    assertFalse(OrderStatus.PICKUP.allowsCustomerCancellation());
    assertFalse(OrderStatus.PICKUP.canTransitionTo(OrderStatus.CANCELLED));
  }
}
