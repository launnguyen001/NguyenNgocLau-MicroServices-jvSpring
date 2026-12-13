package com.example.product_services.mapper;

import com.example.product_services.dto.ProductDtos;
import com.example.product_services.entity.ProductEntity;
import org.springframework.stereotype.Component;

@Component
public class ProductMapper {

  public ProductEntity toEntity(ProductDtos.CreateRequest r) {
    ProductEntity e = new ProductEntity();
    e.setBrandId(r.brandId());
    e.setCategoryId(r.categoryId());
    e.setName(r.name().trim());
    e.setSlug(r.slug().trim());
    e.setDescription(r.description());
    return e;
  }

  public void update(ProductEntity e, ProductDtos.UpdateRequest r) {
    e.setBrandId(r.brandId());
    e.setCategoryId(r.categoryId());
    e.setName(r.name().trim());
    e.setSlug(r.slug().trim());
    e.setDescription(r.description());
  }

  public ProductDtos.Response toResponse(ProductEntity e) {
    return new ProductDtos.Response(
      e.getId(),
      e.getBrandId(),
      e.getCategoryId(),
      e.getName(),
      e.getSlug(),
      e.getDescription(),
      e.getApprovalStatus(),
      e.isActive(),
      e.getSubmittedBySellerId(),
      e.getRejectionReason(),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }
}
