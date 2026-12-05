package com.example.product_services.controller;

import com.example.product_services.dto.ReviewDtos;
import com.example.product_services.service.ReviewService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/reviews")
public class ReviewController {

  private final ReviewService service;

  public ReviewController(ReviewService s) {
    service = s;
  }

  @PostMapping
  public ResponseEntity<ReviewDtos.Response> create(
    @Valid @RequestBody ReviewDtos.CreateRequest r
  ) {
    var v = service.create(r);
    return ResponseEntity.created(URI.create("/api/v1/reviews/" + v.id())).body(
      v
    );
  }

  @GetMapping
  public Page<ReviewDtos.Response> list(
    @RequestParam(required = false) UUID productId,
    @PageableDefault(
      size = 20,
      sort = "createdAt",
      direction = Sort.Direction.DESC
    ) Pageable p
  ) {
    return service.list(productId, p);
  }

  @GetMapping("/{id}")
  public ReviewDtos.Response get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PutMapping("/{id}")
  public ReviewDtos.Response update(
    @PathVariable UUID id,
    @Valid @RequestBody ReviewDtos.UpdateRequest r
  ) {
    return service.update(id, r);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
