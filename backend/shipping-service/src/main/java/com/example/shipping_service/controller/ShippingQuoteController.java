package com.example.shipping_service.controller;



import com.example.shipping_service.dto.ShippingQuoteDtos;
import com.example.shipping_service.service.ShippingQuoteService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/shipping/quotes")
public class ShippingQuoteController {
  private final ShippingQuoteService service;
  public ShippingQuoteController(ShippingQuoteService service){this.service=service;}
  @PostMapping public ResponseEntity<ShippingQuoteDtos.Response> quote(@Valid @RequestBody ShippingQuoteDtos.Request request){
    return ResponseEntity.status(HttpStatus.CREATED).body(service.quote(request));
  }
}
