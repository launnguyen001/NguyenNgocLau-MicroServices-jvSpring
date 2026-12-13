package com.example.product_services.mapper;

import com.example.product_services.dto.ListingMediaDtos;
import com.example.product_services.entity.ListingMediaEntity;
import org.springframework.stereotype.Component;

@Component
public class ListingMediaMapper {

  public ListingMediaEntity toEntity(ListingMediaDtos.CreateRequest r) {
    ListingMediaEntity e = new ListingMediaEntity();
    e.setListingId(r.listingId());
    apply(
      e,
      r.mediaType(),
      r.mediaUrl(),
      r.thumbnailUrl(),
      r.altText(),
      r.displayOrder(),
      r.primary()
    );
    return e;
  }

  public void update(ListingMediaEntity e, ListingMediaDtos.UpdateRequest r) {
    apply(
      e,
      r.mediaType(),
      r.mediaUrl(),
      r.thumbnailUrl(),
      r.altText(),
      r.displayOrder(),
      r.primary()
    );
  }

  private void apply(
    ListingMediaEntity e,
    String type,
    String url,
    String thumbnail,
    String alt,
    int order,
    boolean primary
  ) {
    e.setMediaType(type);
    e.setMediaUrl(url.trim());
    e.setThumbnailUrl(thumbnail);
    e.setAltText(alt);
    e.setDisplayOrder(order);
    e.setPrimary(primary);
  }

  public ListingMediaDtos.Response toResponse(ListingMediaEntity e) {
    return new ListingMediaDtos.Response(
      e.getId(),
      e.getListingId(),
      e.getMediaType(),
      e.getMediaUrl(),
      e.getThumbnailUrl(),
      e.getAltText(),
      e.getDisplayOrder(),
      e.isPrimary(),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }
}
