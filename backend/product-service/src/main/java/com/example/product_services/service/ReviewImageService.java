package com.example.product_services.service;

import com.example.product_services.dto.ReviewImageDtos;
import com.example.product_services.entity.*;
import com.example.product_services.mapper.ReviewImageMapper;
import com.example.product_services.repository.*;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ReviewImageService {

  private final ReviewImageRepository images;
  private final ReviewRepository reviews;
  private final ReviewImageMapper mapper;
  private final ReviewOwnershipGuard ownershipGuard;

  public ReviewImageService(
    ReviewImageRepository i,
    ReviewRepository r,
    ReviewImageMapper m,
    ReviewOwnershipGuard g
  ) {
    images = i;
    reviews = r;
    mapper = m;
    ownershipGuard = g;
  }

  public ReviewImageDtos.Response create(ReviewImageDtos.CreateRequest r) {
    ensureEditable(r.reviewId());
    return mapper.toResponse(images.save(mapper.toEntity(r)));
  }

  @Transactional(readOnly = true)
  public ReviewImageDtos.Response get(UUID id) {
    return mapper.toResponse(find(id));
  }

  @Transactional(readOnly = true)
  public List<ReviewImageDtos.Response> list(UUID reviewId) {
    ensureExists(reviewId);
    return images
      .findByReviewIdOrderByDisplayOrderAsc(reviewId)
      .stream()
      .map(mapper::toResponse)
      .toList();
  }

  public ReviewImageDtos.Response update(
    UUID id,
    ReviewImageDtos.UpdateRequest r
  ) {
    ReviewImageEntity e = find(id);
    ensureEditable(e.getReviewId());
    mapper.update(e, r);
    return mapper.toResponse(images.save(e));
  }

  public void delete(UUID id) {
    ReviewImageEntity e = find(id);
    ensureEditable(e.getReviewId());
    images.delete(e);
  }

  private void ensureEditable(UUID id) {
    ReviewEntity review = ensureExists(id);
    ownershipGuard.requireOwnerOrModerator(review.getCustomerId());
    if (
      !"PENDING".equals(review.getReviewStatus()) &&
      !"REJECTED".equals(review.getReviewStatus())
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Images can only be changed on pending or rejected reviews"
    );
  }

  private ReviewEntity ensureExists(UUID id) {
    return reviews
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Review not found: " + id
        )
      );
  }

  private ReviewImageEntity find(UUID id) {
    return images
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Review image not found: " + id
        )
      );
  }
}
