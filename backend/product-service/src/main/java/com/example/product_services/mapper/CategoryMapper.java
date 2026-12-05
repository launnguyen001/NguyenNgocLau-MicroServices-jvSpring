package com.example.product_services.mapper;

import com.example.product_services.dto.CategoryDtos;
import com.example.product_services.entity.CategoryEntity;
import org.springframework.stereotype.Component;

@Component
public class CategoryMapper {

  public CategoryEntity toEntity(CategoryDtos.CreateRequest r) {
    CategoryEntity e = new CategoryEntity();
    e.setParentCategoryId(r.parentCategoryId());
    e.setName(r.name().trim());
    e.setSlug(r.slug().trim());
    e.setDescription(r.description());
    e.setDisplayOrder(r.displayOrder());
    return e;
  }

  public void update(CategoryEntity e, CategoryDtos.UpdateRequest r) {
    e.setParentCategoryId(r.parentCategoryId());
    e.setName(r.name().trim());
    e.setSlug(r.slug().trim());
    e.setDescription(r.description());
    if (r.active() != null) e.setActive(r.active());
    if (r.displayOrder() != null) e.setDisplayOrder(r.displayOrder());
  }

  public CategoryDtos.Response toResponse(CategoryEntity e) {
    return new CategoryDtos.Response(
      e.getId(),
      e.getParentCategoryId(),
      e.getName(),
      e.getSlug(),
      e.getDescription(),
      e.getApprovalStatus(),
      e.isActive(),
      e.getDisplayOrder(),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }
}
