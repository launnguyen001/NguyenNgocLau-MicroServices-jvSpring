package com.example.product_services.mapper;

import com.example.product_services.dto.SkuDtos;
import com.example.product_services.entity.SkuEntity;
import org.springframework.stereotype.Component;

@Component
public class SkuMapper {

  public SkuEntity toEntity(SkuDtos.CreateRequest r) {
    SkuEntity e = new SkuEntity();
    e.setListingId(r.listingId());
    e.setSellerSku(r.sellerSku().trim());
    e.setPrice(r.price());
    e.setCurrency(r.currency());
    e.setWarehouseAddressId(r.warehouseAddressId());
    return e;
  }

  public void update(SkuEntity e, SkuDtos.UpdateRequest r) {
    e.setSellerSku(r.sellerSku().trim());
    e.setPrice(r.price());
    e.setCurrency(r.currency());
    e.setSkuStatus(r.skuStatus());
  }

  public SkuDtos.Response toResponse(SkuEntity e) {
    return new SkuDtos.Response(
      e.getId(),
      e.getListingId(),
      e.getSellerSku(),
      e.getPrice(),
      e.getCurrency(),
      e.getSkuStatus(),
      e.getWarehouseAddressId(),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }
}
