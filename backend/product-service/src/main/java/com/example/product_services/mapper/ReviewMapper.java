package com.example.product_services.mapper;

import com.example.product_services.dto.ReviewDtos;
import com.example.product_services.entity.ReviewEntity;
import org.springframework.stereotype.Component;

@Component
public class ReviewMapper {

  public ReviewEntity toEntity(ReviewDtos.CreateRequest r) {
    ReviewEntity e = new ReviewEntity();
    e.setProductId(r.productId());
    e.setListingId(r.listingId());
    e.setCustomerId(r.customerId());
    e.setOrderId(r.orderId());
    apply(e, r.rating(), r.title(), r.body());
    return e;
  }

  public void update(ReviewEntity e, ReviewDtos.UpdateRequest r) {
    apply(e, r.rating(), r.title(), r.body());
    e.setReviewStatus("PENDING");
  }

  private void apply(ReviewEntity e, short rating, String title, String body) {
    e.setRating(rating);
    e.setTitle(title);
    e.setBody(body);
  }

  public ReviewDtos.Response toResponse(ReviewEntity e) {
    return new ReviewDtos.Response(
      e.getId(),
      e.getProductId(),
      e.getListingId(),
      e.getCustomerId(),
      e.getOrderId(),
      e.getRating(),
      e.getTitle(),
      e.getBody(),
      e.getReviewStatus(),
      e.getCreatedAt(),
      e.getUpdatedAt()
    );
  }
}
