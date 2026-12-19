package com.example.order_service.model;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class OrderStatusTest {
  @Test
  void shipmentCreationAndPickupAreDifferentTransitions() {
    assertTrue(OrderStatus.CONFIRMED.canTransitionTo(OrderStatus.PACKING));
    assertFalse(OrderStatus.CONFIRMED.canTransitionTo(OrderStatus.PICKUP));
    assertTrue(OrderStatus.READY.canTransitionTo(OrderStatus.PICKUP));
  }

  @Test
  void customerCannotCancelAfterCarrierPickup() {
    assertTrue(OrderStatus.READY.allowsCustomerCancellation());
    assertFalse(OrderStatus.PICKUP.allowsCustomerCancellation());
    assertFalse(OrderStatus.PICKUP.canTransitionTo(OrderStatus.CANCELLED));
  }

  @Test
  void failedDeliveryMovesIntoReturnFlow() {
    assertTrue(OrderStatus.PICKUP.canTransitionTo(OrderStatus.RETURN));
    assertFalse(OrderStatus.RETURN.canTransitionTo(OrderStatus.CANCELLED));
  }
}
