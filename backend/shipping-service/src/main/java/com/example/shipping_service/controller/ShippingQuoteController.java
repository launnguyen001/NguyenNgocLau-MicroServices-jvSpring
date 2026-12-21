package com.example.shipping_service.controller;



import com.example.shipping_service.dto.ShippingQuoteDtos;
import com.example.shipping_service.service.ShippingQuoteService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/shipping/quotes")
public class ShippingQuoteController {
  private final ShippingQuoteService service;
  public ShippingQuoteController(ShippingQuoteService service){this.service=service;}
  @PostMapping public ResponseEntity<ShippingQuoteDtos.Response> quote(@Valid @RequestBody ShippingQuoteDtos.Request request,
      @AuthenticationPrincipal Jwt jwt){
    return ResponseEntity.status(HttpStatus.CREATED).body(service.quote(request, UUID.fromString(jwt.getSubject())));
  }
  @GetMapping("/{id}") public ShippingQuoteDtos.Details get(@PathVariable UUID id,
      @AuthenticationPrincipal Jwt jwt){
    return service.get(id, UUID.fromString(jwt.getSubject()));
  }
}
