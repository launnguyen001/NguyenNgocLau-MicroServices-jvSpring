package com.example.product_services.controller;

import com.example.product_services.dto.CategoryDtos;
import com.example.product_services.service.CategoryService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

  private final CategoryService service;

  public CategoryController(CategoryService service) {
    this.service = service;
  }

  @PostMapping
  public ResponseEntity<CategoryDtos.Response> create(
    @Valid @RequestBody CategoryDtos.CreateRequest r
  ) {
    var v = service.create(r);
    return ResponseEntity.created(
      URI.create("/api/v1/categories/" + v.id())
    ).body(v);
  }

  @GetMapping
  public Page<CategoryDtos.Response> list(
    @PageableDefault(
      size = 20,
      sort = "createdAt",
      direction = Sort.Direction.DESC
    ) Pageable p
  ) {
    return service.list(p);
  }

  @GetMapping("/{id}")
  public CategoryDtos.Response get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PutMapping("/{id}")
  public CategoryDtos.Response update(
    @PathVariable UUID id,
    @Valid @RequestBody CategoryDtos.UpdateRequest r
  ) {
    return service.update(id, r);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
