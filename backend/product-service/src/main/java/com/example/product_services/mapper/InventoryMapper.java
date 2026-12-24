package com.example.product_services.mapper;

import com.example.product_services.dto.InventoryDtos;
import com.example.product_services.entity.*;
import org.springframework.stereotype.Component;

@Component
public class InventoryMapper {

  public InventoryEntity toEntity(InventoryDtos.CreateRequest r) {
    InventoryEntity e = new InventoryEntity();
    e.setSkuId(r.skuId());
    return e;
  }

  public InventoryDtos.Response toResponse(InventoryEntity e) {
    return new InventoryDtos.Response(
      e.getId(),
      e.getSkuId(),
      e.getOnHandQuantity(),
      e.getAllocatedQuantity(),
      e.getReservedQuantity(),
      // Meaning B: on_hand is already the normal sellable pool; reserved is a disjoint pool.
      e.getOnHandQuantity(),
      e.getVersion(),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }

  public InventoryDtos.MovementResponse toMovementResponse(
    InventoryMovementEntity e
  ) {
    return new InventoryDtos.MovementResponse(
      e.getId(),
      e.getInventoryId(),
      e.getMovementType(),
      e.getOnHandDelta(),
      e.getAllocatedDelta(),
      e.getReservedDelta(),
      e.getReferenceType(),
      e.getReferenceId(),
      e.getFlashSaleLineId(),
      e.getCampaignId(),
      e.getReason(),
      e.getIdempotencyKey(),
      e.getCreatedAt()
    );
  }
}
