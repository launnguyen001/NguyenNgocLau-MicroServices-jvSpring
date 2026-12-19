package com.example.shipping_service.controller;
import com.example.shipping_service.client.UserServiceMembershipClient;
import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.repository.ShipmentRepository;
import com.example.shipping_service.service.ShipmentStatusService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/shipments/operations")
public class ShipmentOperationsController {
 private final ShipmentRepository shipments;
 private final UserServiceMembershipClient membershipClient;
 private final ShipmentStatusService statusService;
 public ShipmentOperationsController(ShipmentRepository shipments, UserServiceMembershipClient membershipClient, ShipmentStatusService statusService) {
  this.shipments=shipments; this.membershipClient=membershipClient; this.statusService=statusService;
 }
 @PatchMapping("/{orderId}/status")
 public ShipmentSummary updateStatus(@PathVariable UUID orderId, @Valid @RequestBody AdminStatusRequest request) {
  var auth=SecurityContextHolder.getContext().getAuthentication();
  if(auth==null||auth.getAuthorities().stream().noneMatch(a->"ROLE_ADMIN".equals(a.getAuthority())))
   throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Admin access is required.");
  if(!(auth instanceof JwtAuthenticationToken jwt))
   throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Authenticated admin JWT is required.");
  UUID adminId;
  try { adminId=UUID.fromString(jwt.getToken().getSubject()); }
  catch(IllegalArgumentException ex){throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid admin subject.");}
  ShipmentEntity updated=statusService.updateByAdmin(orderId,request.status().trim().toUpperCase(java.util.Locale.ROOT),
    request.reasonCode(),request.reasonDescription(),request.note(),adminId);
  return ShipmentSummary.from(updated);
 }
 public record AdminStatusRequest(@NotBlank String status,String reasonCode,String reasonDescription,String note) {}
 @GetMapping
 public List<ShipmentSummary> list(){
  var auth=SecurityContextHolder.getContext().getAuthentication();
  boolean admin=auth!=null&&auth.getAuthorities().stream().anyMatch(a->"ROLE_ADMIN".equals(a.getAuthority()));
  if(admin)return shipments.findAllByOrderByCreatedAtDesc().stream().map(ShipmentSummary::from).toList();
  if(!(auth instanceof JwtAuthenticationToken jwt)||auth.getAuthorities().stream().noneMatch(a->"ROLE_SELLER".equals(a.getAuthority())))
   throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Seller or admin access is required.");
  Object claim=jwt.getToken().getClaims().get("seller_ids");
  if(!(claim instanceof Collection<?> values))return List.of();
  UUID userId=UUID.fromString(jwt.getToken().getSubject());
  List<UUID> sellerIds=values.stream().filter(String.class::isInstance).map(String.class::cast).map(UUID::fromString)
    .filter(id->membershipClient.hasPermission(id,userId,"shipping:read")).toList();
  if(sellerIds.isEmpty())return List.of();
  return shipments.findBySellerIdInOrderByCreatedAtDesc(sellerIds).stream().map(ShipmentSummary::from).toList();
 }
 public record ShipmentSummary(UUID id,UUID orderId,UUID sellerId,String provider,UUID shippingQuoteId,
   String carrierOrderCode,long shippingFee,String status,String createFailureCode,String createFailureDescription,
   Instant createdAt,Instant updatedAt){
  static ShipmentSummary from(ShipmentEntity s){return new ShipmentSummary(s.getId(),s.getOrderId(),s.getSellerId(),
    s.getProvider(),s.getShippingQuoteId(),s.getCarrierOrderCode(),s.getShippingFee(),s.getStatus(),
    s.getCreateFailureCode(),s.getCreateFailureDescription(),s.getCreatedAt(),s.getUpdatedAt());}
 }
}
