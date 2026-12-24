package com.example.product_services.mapper;

import com.example.product_services.dto.InventoryReservationDtos;
import com.example.product_services.entity.InventoryReservationEntity;
import org.springframework.stereotype.Component;

@Component
public class InventoryReservationMapper {

  public InventoryReservationEntity toEntity(
    InventoryReservationDtos.CreateRequest r
  ) {
    InventoryReservationEntity e = new InventoryReservationEntity();
    e.setInventoryId(r.inventoryId());
    e.setOrderId(r.orderId());
    e.setQuantity(r.quantity());
    e.setIdempotencyKey(r.idempotencyKey().trim());
    e.setSourceOrder(r.effectiveSourceOrder());
    e.setFlashSaleLineId(r.flashSaleLineId());
    return e;
  }

  public InventoryReservationDtos.Response toResponse(
    InventoryReservationEntity e
  ) {
    return new InventoryReservationDtos.Response(
      e.getId(),
      e.getInventoryId(),
      e.getOrderId(),
      e.getQuantity(),
      e.getIdempotencyKey(),
      e.getSourceOrder(),
      e.getFlashSaleLineId(),
      e.getReservationStatus(),
      e.getCommittedAt(),
      e.getReleasedAt(),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }
}
