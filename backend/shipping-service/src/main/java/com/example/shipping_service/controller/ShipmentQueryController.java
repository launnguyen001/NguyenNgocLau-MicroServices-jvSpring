package com.example.shipping_service.controller;



import com.example.shipping_service.repository.ShipmentRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/shipments/orders")
public class ShipmentQueryController {
  private final ShipmentRepository shipments;
  public ShipmentQueryController(ShipmentRepository shipments){this.shipments=shipments;}
  @GetMapping("/{orderId}/picked-up")
  public Map<String,Boolean> pickedUp(@PathVariable UUID orderId){
    return Map.of("pickedUp",shipments.existsByOrderIdAndStatusIn(orderId,List.of("PICKED_UP","IN_TRANSIT","DELIVERED","RETURNED")));
  }
}
