package com.example.product_services.mapper;

import com.example.product_services.dto.ListingHighlightDtos;
import com.example.product_services.entity.ListingHighlightEntity;
import org.springframework.stereotype.Component;

@Component
public class ListingHighlightMapper {

  public ListingHighlightEntity toEntity(ListingHighlightDtos.CreateRequest r) {
    ListingHighlightEntity e = new ListingHighlightEntity();
    e.setListingId(r.listingId());
    apply(e, r.content(), r.displayOrder());
    return e;
  }

  public void update(
    ListingHighlightEntity e,
    ListingHighlightDtos.UpdateRequest r
  ) {
    apply(e, r.content(), r.displayOrder());
  }

  private void apply(ListingHighlightEntity e, String content, int order) {
    e.setContent(content.trim());
    e.setDisplayOrder(order);
  }

  public ListingHighlightDtos.Response toResponse(ListingHighlightEntity e) {
    return new ListingHighlightDtos.Response(
      e.getId(),
      e.getListingId(),
      e.getContent(),
      e.getDisplayOrder(),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }
}
