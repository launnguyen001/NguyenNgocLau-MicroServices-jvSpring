package com.example.order_service.service;
import com.example.order_service.client.CheckoutClients;
import com.example.order_service.dto.OrderDtos;
import com.example.order_service.entity.OrderEntity;
import com.example.order_service.entity.OrderItemEntity;
import com.example.order_service.repository.OrderPersistence;
import com.example.order_service.repository.OrderRepository;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
@Service
public class OrderOperationsService {
 private final OrderRepository orders;
 private final OrderPersistence persistence;
 private final CheckoutClients clients;
 public OrderOperationsService(OrderRepository orders,OrderPersistence persistence,CheckoutClients clients){this.orders=orders;this.persistence=persistence;this.clients=clients;}
 @Transactional
 public OrderDtos.Response updateStatus(UUID orderId,String nextStatus){
  JwtAuthenticationToken jwt=caller();
  if(jwt.getAuthorities().stream().noneMatch(a->"ROLE_SELLER".equals(a.getAuthority())))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Only a seller can confirm or reject an order.");
  OrderEntity order=orders.findLockedById(orderId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Order not found."));
  Set<UUID> orderSellerIds=new HashSet<>();for(OrderItemEntity item:order.getItems())orderSellerIds.add(item.getSellerId());
  if(orderSellerIds.size()!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Seller actions require a single-seller order.");
  UUID sellerId=orderSellerIds.iterator().next();
  List<UUID> tokenSellerIds=sellerIds(jwt);
  if(!tokenSellerIds.contains(sellerId))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"This order does not belong to one of your seller accounts.");
  UUID userId=UUID.fromString(jwt.getToken().getSubject());
  if(!clients.hasSellerPermission(sellerId,userId,"order:manage"))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Seller membership does not grant order:manage.");
  String status=nextStatus==null?"":nextStatus.toUpperCase(Locale.ROOT);
  if(status.equals(order.getStatus()))return response(order);
  if(!"PENDING".equals(order.getStatus()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Only PENDING orders can be confirmed or rejected by a seller.");
  if(!Set.of("CONFIRMED","CANCELLED").contains(status))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Seller status must be CONFIRMED or CANCELLED.");
  if(clients.shipmentPickedUp(orderId))throw new ResponseStatusException(HttpStatus.CONFLICT,"Carrier has already picked up this shipment.");
  if("CONFIRMED".equals(status)){
   for(OrderItemEntity item:order.getItems())clients.commit(item.getReservationId());
   return response(persistence.transition(order,"CONFIRMED","OrderConfirmed","order.confirmed.v1"));
  }
  for(OrderItemEntity item:order.getItems()){
   var reservation=clients.reservation(item.getReservationId());
   if(reservation==null)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Could not verify inventory reservation state.");
   if("ACTIVE".equals(reservation.reservationStatus()))clients.release(item.getReservationId());
   else if("COMMITTED".equals(reservation.reservationStatus()))clients.restock(item.getInventoryId(),item.getQuantity(),"seller-reject:"+item.getId());
  }
  return response(persistence.transition(order,"CANCELLED","OrderRejected","order.cancelled.v1"));
 }
 private JwtAuthenticationToken caller(){var auth=SecurityContextHolder.getContext().getAuthentication();if(!(auth instanceof JwtAuthenticationToken jwt))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Seller authentication is required.");return jwt;}
 private List<UUID> sellerIds(JwtAuthenticationToken jwt){Object claim=jwt.getToken().getClaims().get("seller_ids");if(!(claim instanceof Collection<?> values))return List.of();return values.stream().filter(String.class::isInstance).map(String.class::cast).map(UUID::fromString).toList();}
 private OrderDtos.Response response(OrderEntity o){return new OrderDtos.Response(o.getId(),o.getCustomerId(),o.getStatus(),o.getSubtotal(),o.getShippingFee(),o.getShippingProvider(),o.getShippingQuoteId(),o.getCurrency(),o.getAddressId(),o.getRecipientName(),o.getRecipientPhone(),o.getCountryCode(),o.getPostalCode(),o.getRegion(),o.getCity(),o.getDistrict(),o.getWard(),o.getAddressLine1(),o.getAddressLine2(),o.getItems().stream().map(i->new OrderDtos.LineResponse(i.getId(),i.getSkuId(),i.getListingId(),i.getSellerId(),i.getQuantity(),i.getUnitPrice(),i.getCurrency(),i.getSkuLabel())).toList(),o.getCreatedAt(),o.getUpdatedAt());}
}