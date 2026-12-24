package com.example.order_service.controller;

import com.example.order_service.dto.CartDtos;
import com.example.order_service.service.CartService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/cart")
public class CartController {
  private final CartService service;

  public CartController(CartService service) {
    this.service = service;
  }

  @GetMapping
  public CartDtos.Cart view() {
    return service.view();
  }

  @PostMapping("/items")
  public CartDtos.Cart add(@Valid @RequestBody CartDtos.AddItemRequest request) {
    return service.add(request);
  }

  @PutMapping("/items/{skuId}")
  public CartDtos.Cart update(@PathVariable UUID skuId, @Valid @RequestBody CartDtos.UpdateItemRequest request) {
    return service.update(skuId, request);
  }

  @PutMapping("/lines/{itemId}")
  public CartDtos.Cart updateLine(@PathVariable UUID itemId,
      @Valid @RequestBody CartDtos.UpdateItemRequest request) {
    return service.updateLine(itemId, request);
  }

  @DeleteMapping("/items/{skuId}")
  public CartDtos.Cart remove(@PathVariable UUID skuId) {
    return service.remove(skuId);
  }

  @DeleteMapping("/lines/{itemId}")
  public CartDtos.Cart removeLine(@PathVariable UUID itemId) {
    return service.removeLine(itemId);
  }

  @DeleteMapping
  public CartDtos.Cart clear() {
    return service.clear();
  }
}
