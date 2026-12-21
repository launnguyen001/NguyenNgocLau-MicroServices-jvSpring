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
import com.example.product_services.service.ProductSearchService;
import org.springframework.security.core.context.SecurityContextHolder;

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

  @PostMapping("/submissions")
  public ResponseEntity<ProductDtos.Response> submit(
    @Valid @RequestBody ProductDtos.SubmissionRequest request
  ) {
    var product = service.submit(request);
    return ResponseEntity.created(URI.create("/api/v1/products/" + product.id())).body(product);
  }

  @PutMapping("/{id}/submission")
  public ProductDtos.Response updateSubmission(
    @PathVariable UUID id,
    @Valid @RequestBody ProductDtos.SubmissionRequest request
  ) {
    return service.updateSubmission(id, request);
  }

  @GetMapping("/submissions/mine")
  public Page<ProductDtos.Response> mySubmissions(
    @PageableDefault(size = 100, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
  ) {
    return service.mySubmissions(pageable);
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
    boolean administrator = SecurityContextHolder.getContext().getAuthentication() != null &&
      SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
        .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    return search.search(q.trim(), page, size, administrator);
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

  @PatchMapping("/{id}/approval")
  public ProductDtos.Response updateApproval(
    @PathVariable UUID id,
    @Valid @RequestBody ProductDtos.ApprovalRequest request
  ) {
    return service.updateApproval(id, request);
  }

  @PatchMapping("/{id}/active")
  public ProductDtos.Response updateActive(
    @PathVariable UUID id,
    @Valid @RequestBody ProductDtos.ActiveRequest request
  ) {
    return service.updateActive(id, request.active());
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
