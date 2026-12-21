package com.example.product_services.service;

import com.example.product_services.dto.ReviewDtos;
import com.example.product_services.entity.*;
import com.example.product_services.mapper.ReviewMapper;
import com.example.product_services.repository.*;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ReviewService {

  private final ReviewRepository reviews;
  private final ProductRepository products;
  private final ProductListingRepository listings;
  private final ReviewMapper mapper;
  private final ReviewOwnershipGuard ownershipGuard;

  public ReviewService(
    ReviewRepository r,
    ProductRepository p,
    ProductListingRepository l,
    ReviewMapper m,
    ReviewOwnershipGuard g
  ) {
    reviews = r;
    products = p;
    listings = l;
    mapper = m;
    ownershipGuard = g;
  }

  public ReviewDtos.Response create(ReviewDtos.CreateRequest r) {
    ownershipGuard.requireCurrentUser(r.customerId());
    if (!products.existsById(r.productId())) throw new ResponseStatusException(
      HttpStatus.NOT_FOUND,
      "Product not found: " + r.productId()
    );
    if (r.listingId() != null) {
      ProductListingEntity l = listings
        .findById(r.listingId())
        .orElseThrow(() ->
          new ResponseStatusException(
            HttpStatus.NOT_FOUND,
            "Listing not found: " + r.listingId()
          )
        );
      if (
        !l.getProductId().equals(r.productId())
      ) throw new ResponseStatusException(
        HttpStatus.BAD_REQUEST,
        "Listing does not belong to the specified product"
      );
    }
    return mapper.toResponse(reviews.save(mapper.toEntity(r)));
  }

  @Transactional(readOnly = true)
  public ReviewDtos.Response get(UUID id) {
    return mapper.toResponse(find(id));
  }

  @Transactional(readOnly = true)
  public Page<ReviewDtos.Response> list(UUID productId, Pageable p) {
    if (productId == null) return reviews
      .findByReviewStatus("APPROVED", p)
      .map(mapper::toResponse);
    return reviews
      .findByProductIdAndReviewStatus(productId, "APPROVED", p)
      .map(mapper::toResponse);
  }

  public ReviewDtos.Response update(UUID id, ReviewDtos.UpdateRequest r) {
    ReviewEntity e = find(id);
    ownershipGuard.requireOwnerOrModerator(e.getCustomerId());
    if (
      !"PENDING".equals(e.getReviewStatus()) &&
      !"REJECTED".equals(e.getReviewStatus())
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Only pending or rejected reviews can be edited"
    );
    mapper.update(e, r);
    return mapper.toResponse(reviews.save(e));
  }

  public void delete(UUID id) {
    ReviewEntity e = find(id);
    ownershipGuard.requireOwnerOrModerator(e.getCustomerId());
    if (
      !"PENDING".equals(e.getReviewStatus()) &&
      !"REJECTED".equals(e.getReviewStatus())
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Only pending or rejected reviews can be deleted"
    );
    reviews.delete(e);
  }

  private ReviewEntity find(UUID id) {
    return reviews
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Review not found: " + id
        )
      );
  }
}
