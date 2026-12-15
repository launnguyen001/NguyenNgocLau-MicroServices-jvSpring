package com.example.product_services.controller;

import com.example.product_services.service.ListingSearchService;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/listings/search")
public class ListingSearchController {

  private final ListingSearchService search;

  public ListingSearchController(ListingSearchService search) {
    this.search = search;
  }

  @GetMapping
  public ListingSearchService.SearchResult search(
    @RequestParam(required = false) String q,
    @RequestParam(required = false) UUID brandId,
    @RequestParam(required = false) UUID categoryId,
    @RequestParam(required = false) UUID sellerId,
    @RequestParam(required = false) BigDecimal minPrice,
    @RequestParam(required = false) BigDecimal maxPrice,
    @RequestParam(required = false) Boolean onSale,
    @RequestParam(defaultValue = "VND") String currency,
    @RequestParam(defaultValue = "relevance") String sort,
    @RequestParam(defaultValue = "0") int page,
    @RequestParam(defaultValue = "20") int size
  ) {
    if (page < 0 || size < 1 || size > 100) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "page must be non-negative and size must be between 1 and 100");
    }
    if (minPrice != null && minPrice.signum() < 0 || maxPrice != null && maxPrice.signum() < 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "price filters must be non-negative");
    }
    if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "minPrice must not exceed maxPrice");
    }
    if (!currency.matches("[A-Z]{3}")) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "currency must be a three-letter uppercase code");
    }
    if (!java.util.Set.of("relevance", "price_asc", "price_desc", "newest", "updated").contains(sort)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "unsupported sort value");
    }
    try {
      return search.search(q, brandId, categoryId, sellerId, minPrice, maxPrice, onSale, currency, sort, page, size);
    } catch (RuntimeException ex) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Listing search is unavailable", ex);
    }
  }
}
