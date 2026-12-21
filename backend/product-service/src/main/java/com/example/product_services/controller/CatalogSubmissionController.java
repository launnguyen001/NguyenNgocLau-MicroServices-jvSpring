package com.example.product_services.controller;

import com.example.product_services.dto.CatalogSubmissionDtos;
import com.example.product_services.service.CatalogSubmissionService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/catalog-submissions")
public class CatalogSubmissionController {
  private final CatalogSubmissionService service;

  public CatalogSubmissionController(CatalogSubmissionService service) {
    this.service = service;
  }

  @PostMapping("/brands")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> submitBrand(@Valid @RequestBody CatalogSubmissionDtos.BrandRequest request) {
    return service.submitBrand(request);
  }

  @PutMapping("/brands/{id}")
  public Map<String,Object> updateBrand(@PathVariable UUID id, @Valid @RequestBody CatalogSubmissionDtos.BrandRequest request) {
    return service.updateBrand(id, request);
  }

  @PostMapping("/categories")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> submitCategory(@Valid @RequestBody CatalogSubmissionDtos.CategoryRequest request) {
    return service.submitCategory(request);
  }

  @PutMapping("/categories/{id}")
  public Map<String,Object> updateCategory(@PathVariable UUID id, @Valid @RequestBody CatalogSubmissionDtos.CategoryRequest request) {
    return service.updateCategory(id, request);
  }

  @GetMapping("/mine")
  public List<Map<String, Object>> mine() {
    return service.mine();
  }
}
