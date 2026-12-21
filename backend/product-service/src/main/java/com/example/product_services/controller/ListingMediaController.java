package com.example.product_services.controller;

import com.example.product_services.dto.ListingMediaDtos;
import com.example.product_services.service.ListingMediaService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ListingMediaController {

  private final ListingMediaService service;

  public ListingMediaController(ListingMediaService s) {
    service = s;
  }

  @PostMapping("/listing-media")
  public ResponseEntity<ListingMediaDtos.Response> create(
    @Valid @RequestBody ListingMediaDtos.CreateRequest r
  ) {
    var v = service.create(r);
    return ResponseEntity.created(
      URI.create("/api/v1/listing-media/" + v.id())
    ).body(v);
  }

  @GetMapping("/listing-media/{id}")
  public ListingMediaDtos.Response get(@PathVariable UUID id) {
    return service.get(id);
  }

  @GetMapping("/listings/{listingId}/media")
  public List<ListingMediaDtos.Response> list(@PathVariable UUID listingId) {
    return service.list(listingId);
  }

  @PutMapping("/listing-media/{id}")
  public ListingMediaDtos.Response update(
    @PathVariable UUID id,
    @Valid @RequestBody ListingMediaDtos.UpdateRequest r
  ) {
    return service.update(id, r);
  }

  @DeleteMapping("/listing-media/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }
}
