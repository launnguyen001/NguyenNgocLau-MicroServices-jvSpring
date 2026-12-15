package com.example.product_services.controller;

import com.example.product_services.dto.ListingHighlightDtos;
import com.example.product_services.service.ListingHighlightService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ListingHighlightController {

  private final ListingHighlightService service;

  public ListingHighlightController(ListingHighlightService s) {
    service = s;
  }

  @PostMapping("/listing-highlights")
  public ResponseEntity<ListingHighlightDtos.Response> create(
    @Valid @RequestBody ListingHighlightDtos.CreateRequest r
  ) {
    var v = service.create(r);
    return ResponseEntity.created(
      URI.create("/api/v1/listing-highlights/" + v.id())
    ).body(v);
  }

  @GetMapping("/listing-highlights/{id}")
  public ListingHighlightDtos.Response get(@PathVariable UUID id) {
    return service.get(id);
  }

  @GetMapping("/listings/{listingId}/highlights")
  public List<ListingHighlightDtos.Response> list(
    @PathVariable UUID listingId
  ) {
    return service.list(listingId);
  }

  @PutMapping("/listing-highlights/{id}")
  public ListingHighlightDtos.Response update(
    @PathVariable UUID id,
    @Valid @RequestBody ListingHighlightDtos.UpdateRequest r
  ) {
    return service.update(id, r);
  }

  @DeleteMapping("/listing-highlights/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
