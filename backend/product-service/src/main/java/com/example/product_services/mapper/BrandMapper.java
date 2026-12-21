package com.example.product_services.mapper;

import com.example.product_services.dto.BrandDtos;
import com.example.product_services.entity.BrandEntity;
import org.springframework.stereotype.Component;

@Component
public class BrandMapper {

  public BrandEntity toEntity(BrandDtos.CreateRequest r) {
    BrandEntity e = new BrandEntity();
    e.setName(r.name().trim());
    e.setSlug(r.slug().trim());
    e.setDescription(r.description());
    return e;
  }

  public void update(BrandEntity e, BrandDtos.UpdateRequest r) {
    e.setName(r.name().trim());
    e.setSlug(r.slug().trim());
    e.setDescription(r.description());
    if (r.active() != null) e.setActive(r.active());
  }

  public BrandDtos.Response toResponse(BrandEntity e) {
    return new BrandDtos.Response(
      e.getId(),
      e.getName(),
      e.getSlug(),
      e.getDescription(),
      e.getApprovalStatus(),
      e.isActive(),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }
}
