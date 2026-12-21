package com.example.product_services.mapper;

import com.example.product_services.dto.ReviewImageDtos;
import com.example.product_services.entity.ReviewImageEntity;
import org.springframework.stereotype.Component;

@Component
public class ReviewImageMapper {

  public ReviewImageEntity toEntity(ReviewImageDtos.CreateRequest r) {
    ReviewImageEntity e = new ReviewImageEntity();
    e.setReviewId(r.reviewId());
    apply(e, r.imageUrl(), r.altText(), r.displayOrder());
    return e;
  }

  public void update(ReviewImageEntity e, ReviewImageDtos.UpdateRequest r) {
    apply(e, r.imageUrl(), r.altText(), r.displayOrder());
  }

  private void apply(ReviewImageEntity e, String url, String alt, int order) {
    e.setImageUrl(url.trim());
    e.setAltText(alt);
    e.setDisplayOrder(order);
  }

  public ReviewImageDtos.Response toResponse(ReviewImageEntity e) {
    return new ReviewImageDtos.Response(
      e.getId(),
      e.getReviewId(),
      e.getImageUrl(),
      e.getAltText(),
      e.getDisplayOrder(),
      e.getCreatedAt()
    );
  }
}
