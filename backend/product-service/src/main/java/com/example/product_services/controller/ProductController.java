package com.example.product_services.controller;

import com.example.product_services.dto.ProductDtos;
import com.example.product_services.service.ProductService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import com.example.product_services.service.ProductSearchService;

@RestController
@RequestMapping("/api/v1/products")
public class ProductController {

  private final ProductService service;
  private final ProductSearchService search;

  public ProductController(ProductService service, ProductSearchService search) {
    this.service = service;
    this.search = search;
  }

  @PostMapping
  public ResponseEntity<ProductDtos.Response> create(
    @Valid @RequestBody ProductDtos.CreateRequest r
  ) {
    var v = service.create(r);
    return ResponseEntity.created(
      URI.create("/api/v1/products/" + v.id())
    ).body(v);
  }

  @GetMapping
  public Page<ProductDtos.Response> list(
    @PageableDefault(
      size = 20,
      sort = "createdAt",
      direction = Sort.Direction.DESC
    ) Pageable p
  ) {
    return service.list(p);
  }

  @GetMapping("/search")
  public Page<ProductDtos.Response> search(
    @RequestParam String q,
    @RequestParam(defaultValue = "0") int page,
    @RequestParam(defaultValue = "20") int size
  ) {
    if (q.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "q must not be blank");
    if (page < 0 || size < 1 || size > 100) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be non-negative and size must be between 1 and 100");
    }
    return search.search(q.trim(), page, size);
  }

  @GetMapping("/{id}")
  public ProductDtos.Response get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PutMapping("/{id}")
  public ProductDtos.Response update(
    @PathVariable UUID id,
    @Valid @RequestBody ProductDtos.UpdateRequest r
  ) {
    return service.update(id, r);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
