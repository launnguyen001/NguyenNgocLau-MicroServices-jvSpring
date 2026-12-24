package com.example.order_service.service;
import com.example.order_service.dto.OrderDtos;
import com.example.order_service.dto.OrderOperationsDtos;
import com.example.order_service.entity.OrderEntity;
import com.example.order_service.entity.OrderItemEntity;
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.client.CheckoutClients;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
@Service
public class OrderQueryService {
 private final OrderRepository orders;
 private final CheckoutClients clients;
 public OrderQueryService(OrderRepository orders,CheckoutClients clients){this.orders=orders;this.clients=clients;}
 @Transactional(readOnly=true)
 public Page<OrderDtos.Response> customerOrders(int page,int size){
  UUID customer=caller();
  return orders.findByCustomerIdOrderByCreatedAtDesc(customer,PageRequest.of(page,size)).map(this::response);
 }
 @Transactional(readOnly=true)
 public Page<?> operationsOrders(int page,int size,UUID selectedSellerId){
  var auth=SecurityContextHolder.getContext().getAuthentication();
  boolean admin=auth!=null&&auth.getAuthorities().stream().anyMatch(a->"ROLE_ADMIN".equals(a.getAuthority()));
  Pageable pageable=PageRequest.of(page,size,Sort.by(Sort.Direction.DESC,"createdAt"));
  if(admin)return orders.findAll(pageable).map(this::response);
  if(!(auth instanceof JwtAuthenticationToken jwt)||auth.getAuthorities().stream().noneMatch(a->"ROLE_SELLER".equals(a.getAuthority())))
   throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Seller or admin access is required.");
  List<UUID> sellerIds=sellerIds(jwt);
  if(sellerIds.isEmpty())return Page.empty(pageable);
  if(selectedSellerId==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"sellerId is required for seller operations.");
  if(!sellerIds.contains(selectedSellerId))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Seller membership is not present in the authenticated token.");
  UUID userId=UUID.fromString(jwt.getToken().getSubject());
  if(!clients.hasSellerPermission(selectedSellerId,userId,"order:read"))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Seller membership does not grant order:read.");
  List<UUID> selected=List.of(selectedSellerId);
  return orders.findDistinctByItemsSellerIdIn(selected,pageable).map(order->sellerResponse(order,selected));
 }
 private OrderDtos.Response response(OrderEntity o){
  return new OrderDtos.Response(o.getId(),o.getCustomerId(),o.getStatus(),o.getSubtotal(),o.getShippingFee(),o.getShippingProvider(),o.getShippingQuoteId(),o.getCurrency(),
   o.getAddressId(),o.getRecipientName(),o.getRecipientPhone(),o.getCountryCode(),o.getPostalCode(),o.getRegion(),o.getCity(),o.getDistrict(),o.getWard(),o.getAddressLine1(),o.getAddressLine2(),
   o.getItems().stream().map(this::line).toList(),o.getCreatedAt(),o.getUpdatedAt());
 }
 private OrderOperationsDtos.SellerOrderResponse sellerResponse(OrderEntity o,List<UUID> sellerIds){
  List<OrderItemEntity> items=o.getItems().stream().filter(i->sellerIds.contains(i.getSellerId())).toList();
  UUID seller=items.isEmpty()?null:items.get(0).getSellerId();
  BigDecimal subtotal=items.stream().map(i->i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity()))).reduce(BigDecimal.ZERO,BigDecimal::add);
  var address=new OrderOperationsDtos.DeliveryAddress(o.getRecipientName(),o.getRecipientPhone(),o.getCountryCode(),o.getPostalCode(),o.getRegion(),o.getCity(),o.getDistrict(),o.getWard(),o.getAddressLine1(),o.getAddressLine2());
  return new OrderOperationsDtos.SellerOrderResponse(o.getId(),o.getCustomerId(),o.getStatus(),subtotal,o.getShippingFee(),o.getShippingProvider(),o.getCurrency(),seller,address,items.stream().map(this::line).toList(),o.getCreatedAt(),o.getUpdatedAt());
 }
 private OrderDtos.LineResponse line(OrderItemEntity i){return new OrderDtos.LineResponse(i.getId(),i.getSkuId(),i.getListingId(),i.getProductId(),i.getSellerId(),i.getBrandId(),i.getCategoryId(),i.getQuantity(),i.getUnitPrice(),i.getCurrency(),i.getSkuLabel(),i.getFlashSaleCampaignId(),i.getFlashSaleLineId(),i.getFlashSaleSalePrice());}
 private UUID caller(){var auth=SecurityContextHolder.getContext().getAuthentication();if(!(auth instanceof JwtAuthenticationToken jwt))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Customer authentication is required.");try{return UUID.fromString(jwt.getToken().getSubject());}catch(IllegalArgumentException ex){throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid JWT subject.");}}
 private List<UUID> sellerIds(JwtAuthenticationToken jwt){Object claim=jwt.getToken().getClaims().get("seller_ids");if(!(claim instanceof Collection<?> values))return List.of();return values.stream().filter(String.class::isInstance).map(String.class::cast).map(UUID::fromString).toList();}
}
