package com.example.product_services.service;

import com.example.product_services.entity.InventoryMovementEntity;
import com.example.product_services.repository.InventoryMovementRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Append-only inventory movement writer. Meaning B invariant:
 * on_hand_delta + allocated_delta + reserved_delta = 0 for every pool transfer;
 * COMMIT sums to -q (consumption) and RESTOCK/RECEIPT sums to +q (supply).
 */
@Component
public class InventoryMovementRecorder {

  private final InventoryMovementRepository movements;

  public InventoryMovementRecorder(InventoryMovementRepository movements) {
    this.movements = movements;
  }

  public void record(
    UUID inventoryId,
    UUID reservationId,
    String type,
    long onHandDelta,
    long allocatedDelta,
    long reservedDelta,
    UUID referenceId,
    UUID campaignId,
    UUID lineId,
    String reason,
    String idempotencyKey
  ) {
    InventoryMovementEntity movement = new InventoryMovementEntity();
    movement.setInventoryId(inventoryId);
    movement.setReservationId(reservationId);
    movement.setMovementType(type);
    movement.setOnHandDelta(onHandDelta);
    movement.setAllocatedDelta(allocatedDelta);
    movement.setReservedDelta(reservedDelta);
    movement.setReferenceType("ORDER");
    movement.setReferenceId(referenceId);
    movement.setCampaignId(campaignId);
    movement.setFlashSaleLineId(lineId);
    movement.setReason(reason);
    movement.setIdempotencyKey(idempotencyKey);
    movements.save(movement);
  }
}
