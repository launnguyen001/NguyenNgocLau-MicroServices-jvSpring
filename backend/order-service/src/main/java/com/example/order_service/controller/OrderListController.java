package com.example.order_service.controller;
import com.example.order_service.dto.OrderDtos;
import com.example.order_service.service.OrderQueryService;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/v1/orders")
public class OrderListController {
 private final OrderQueryService queries;
 public OrderListController(OrderQueryService queries){this.queries=queries;}
 @GetMapping
 public Page<OrderDtos.Response> mine(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
  if(page<0||size<1||size>100)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Invalid pagination.");
  return queries.customerOrders(page,size);
 }
}