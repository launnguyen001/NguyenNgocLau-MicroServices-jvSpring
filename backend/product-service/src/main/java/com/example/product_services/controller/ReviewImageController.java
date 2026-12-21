package com.example.product_services.controller;

import com.example.product_services.dto.ReviewImageDtos;
import com.example.product_services.service.ReviewImageService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReviewImageController {

  private final ReviewImageService service;

  public ReviewImageController(ReviewImageService s) {
    service = s;
  }

  @PostMapping("/review-images")
  public ResponseEntity<ReviewImageDtos.Response> create(
    @Valid @RequestBody ReviewImageDtos.CreateRequest r
  ) {
    var v = service.create(r);
    return ResponseEntity.created(
      URI.create("/api/v1/review-images/" + v.id())
    ).body(v);
  }

  @GetMapping("/review-images/{id}")
  public ReviewImageDtos.Response get(@PathVariable UUID id) {
    return service.get(id);
  }

  @GetMapping("/reviews/{reviewId}/images")
  public List<ReviewImageDtos.Response> list(@PathVariable UUID reviewId) {
    return service.list(reviewId);
  }

  @PutMapping("/review-images/{id}")
  public ReviewImageDtos.Response update(
    @PathVariable UUID id,
    @Valid @RequestBody ReviewImageDtos.UpdateRequest r
  ) {
    return service.update(id, r);
  }

  @DeleteMapping("/review-images/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
