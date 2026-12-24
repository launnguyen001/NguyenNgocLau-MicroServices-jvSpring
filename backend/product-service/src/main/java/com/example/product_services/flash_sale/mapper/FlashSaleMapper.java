package com.example.product_services.flash_sale.mapper;

import com.example.product_services.flash_sale.dto.FlashSaleDtos;
import com.example.product_services.flash_sale.entity.*;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class FlashSaleMapper {

  public FlashSaleEntity toEntity(FlashSaleDtos.CreateCampaignRequest r) {
    FlashSaleEntity e = new FlashSaleEntity();
    e.setName(r.name().trim());
    e.setRegistrationStartAt(r.registrationStartAt());
    e.setRegistrationEndAt(r.registrationEndAt());
    e.setSaleStartAt(r.saleStartAt());
    e.setSaleEndAt(r.saleEndAt());
    return e;
  }

  public FlashSaleDtos.CampaignResponse toResponse(FlashSaleEntity e) {
    return new FlashSaleDtos.CampaignResponse(
      e.getId(), e.getName(), e.getStatus(),
      e.getRegistrationStartAt(), e.getRegistrationEndAt(),
      e.getSaleStartAt(), e.getSaleEndAt(), e.getClosedAt(),
      e.getCreatedAt(), e.getUpdatedAt()
    );
  }

  public FlashSaleLineEntity toLineEntity(
    UUID campaignId, UUID sellerId, FlashSaleDtos.RegisterLineRequest r
  ) {
    FlashSaleLineEntity e = new FlashSaleLineEntity();
    e.setFlashSaleId(campaignId);
    e.setSellerId(sellerId);
    e.setSkuId(r.skuId());
    e.setRegisteredQuantity(r.registeredQuantity());
    e.setSalePrice(r.salePrice());
    e.setCurrency(r.currency() == null || r.currency().isBlank() ? "VND" : r.currency());
    return e;
  }

  public FlashSaleDtos.LineResponse toLineResponse(
    FlashSaleLineEntity line, String campaignStatus, FlashSaleAllocationEntity allocation
  ) {
    return new FlashSaleDtos.LineResponse(
      line.getId(), line.getFlashSaleId(), campaignStatus, line.getSellerId(), line.getSkuId(),
      allocation == null ? null : allocation.getInventoryId(),
      line.getRegisteredQuantity(), line.getSalePrice(), line.getCurrency(), line.getStatus(),
      allocation == null ? 0L : allocation.getAllocatedQuantity(),
      line.getApprovedAt(), line.getCreatedAt()
    );
  }
}
