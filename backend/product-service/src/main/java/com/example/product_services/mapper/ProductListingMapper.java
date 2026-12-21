package com.example.product_services.mapper;

import com.example.product_services.dto.ProductListingDtos;
import com.example.product_services.entity.ProductListingEntity;
import org.springframework.stereotype.Component;

@Component
public class ProductListingMapper {

  public ProductListingEntity toEntity(ProductListingDtos.CreateRequest r) {
    ProductListingEntity e = new ProductListingEntity();
    e.setProductId(r.productId());
    e.setSellerId(r.sellerId());
    e.setTitle(r.title());
    e.setDescription(r.description());
    return e;
  }

  public void update(
    ProductListingEntity e,
    ProductListingDtos.UpdateRequest r
  ) {
    e.setTitle(r.title());
    e.setDescription(r.description());
  }

  public ProductListingDtos.Response toResponse(ProductListingEntity e) {
    return new ProductListingDtos.Response(
      e.getId(),
      e.getProductId(),
      e.getSellerId(),
      e.getTitle(),
      e.getDescription(),
      e.getListingStatus(),
      e.getCreatedAt(),
      e.getUpdatedAt(),
      e.getRejectionReason()
    );
  }
}
